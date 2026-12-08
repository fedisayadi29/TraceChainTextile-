package com.tracechain.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.gateway.support.TestSecrets;
import com.tracechain.gateway.support.UpstreamStub;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Gateway complète (sécurité + routage) devant un passport-service simulé. La configuration
 * passe par les mêmes variables d'environnement qu'en production ; secrets générés à l'exécution.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayIntegrationTest {

    private static final UpstreamStub UPSTREAM = new UpstreamStub();
    private static final String MANUFACTURER_PASSWORD = TestSecrets.randomPassword();
    private static final String AUDITOR_PASSWORD = TestSecrets.randomPassword();
    private static final String ALLOWED_ORIGIN = "http://localhost:3000";

    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) {
        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
        registry.add("PASSPORT_SERVICE_URI", UPSTREAM::baseUrl);
        registry.add("JWT_SECRET", () -> TestSecrets.randomBase64Key(48));
        registry.add("DEMO_MANUFACTURER_USERNAME", () -> "fabricant");
        registry.add("DEMO_MANUFACTURER_PASSWORD_BCRYPT", () -> bcrypt.encode(MANUFACTURER_PASSWORD));
        registry.add("DEMO_AUDITOR_USERNAME", () -> "auditeur");
        registry.add("DEMO_AUDITOR_PASSWORD_BCRYPT", () -> bcrypt.encode(AUDITOR_PASSWORD));
        registry.add("CORS_ALLOWED_ORIGINS", () -> ALLOWED_ORIGIN);
    }

    @Autowired
    private WebTestClient client;
    @Autowired
    private JwtEncoder jwtEncoder;

    @BeforeEach
    void resetUpstream() {
        UPSTREAM.reset();
    }

    private String login(String username, String password) {
        Map<?, ?> body = client.post().uri("/auth/token").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", username, "password", password))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        assertThat(body.get("tokenType")).isEqualTo("Bearer");
        return (String) body.get("accessToken");
    }

    @Test
    void tokenEndpointIssuesABearerTokenWithTheRole() {
        client.post().uri("/auth/token").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", "auditeur", "password", AUDITOR_PASSWORD))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.tokenType").isEqualTo("Bearer")
                .jsonPath("$.expiresIn").isEqualTo(3600)
                .jsonPath("$.roles[0]").isEqualTo("AUDITOR");
    }

    @Test
    void wrongPasswordIs401ProblemDetail() {
        client.post().uri("/auth/token").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", "fabricant", "password", AUDITOR_PASSWORD))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().jsonPath("$.detail").isEqualTo("identifiant ou mot de passe incorrect");
    }

    @Test
    void incompleteTokenRequestIs400() {
        client.post().uri("/auth/token").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", "fabricant"))
                .exchange()
                .expectStatus().isBadRequest()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void withoutTokenProtectedRouteIs401AndNeverReachesUpstream() {
        client.get().uri("/api/v1/products")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.title").isEqualTo("Non authentifié")
                .jsonPath("$.instance").isEqualTo("/api/v1/products");
        assertThat(UPSTREAM.last()).isNull();
    }

    @Test
    void auditorWritingIs403() {
        String token = login("auditeur", AUDITOR_PASSWORD);

        client.post().uri("/api/v1/products").headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody().jsonPath("$.title").isEqualTo("Accès refusé");
        assertThat(UPSTREAM.last()).isNull();
    }

    @Test
    void auditorReadingAndCheckingIntegrityIs200() {
        String token = login("auditeur", AUDITOR_PASSWORD);

        client.get().uri("/api/v1/lots/4/integrity").headers(h -> h.setBearerAuth(token))
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.path").isEqualTo("/api/v1/lots/4/integrity");
    }

    @Test
    void manufacturerWritingIsForwarded() {
        String token = login("fabricant", MANUFACTURER_PASSWORD);

        client.post().uri("/api/v1/products").headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{}")
                .exchange()
                .expectStatus().isCreated();
        assertThat(UPSTREAM.last().method()).isEqualTo("POST");
        assertThat(UPSTREAM.last().path()).isEqualTo("/api/v1/products");
    }

    @Test
    void publicPassportRouteNeedsNoTokenAndIsRewritten() {
        client.get().uri("/public/passport/LOT-2026-001")
                .exchange()
                .expectStatus().isOk();
        assertThat(UPSTREAM.last().path()).isEqualTo("/api/v1/public/passport/LOT-2026-001");
        assertThat(UPSTREAM.last().authorization()).isNull();
    }

    @Test
    void openApiDocumentationIsPublicAndForwardedToThePassportService() {
        client.get().uri("/v3/api-docs")
                .exchange()
                .expectStatus().isOk();
        assertThat(UPSTREAM.last().path()).isEqualTo("/v3/api-docs");
        assertThat(UPSTREAM.last().authorization()).isNull();
    }

    @Test
    void expiredTokenIs401WithInvalidTokenChallenge() {
        Instant past = Instant.now().minusSeconds(7200);
        String expired = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("tracechain-gateway").subject("fabricant")
                        .issuedAt(past).expiresAt(past.plusSeconds(3600))
                        .claim("roles", List.of("MANUFACTURER")).build())).getTokenValue();

        client.get().uri("/api/v1/products").headers(h -> h.setBearerAuth(expired))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().value(HttpHeaders.WWW_AUTHENTICATE, v -> assertThat(v).contains("invalid_token"))
                .expectBody().jsonPath("$.detail").value(d -> assertThat((String) d).startsWith("jeton expiré"));
        assertThat(UPSTREAM.last()).isNull();
    }

    @Test
    void tokenWithAnUnknownIssuerIs401() {
        Instant now = Instant.now();
        String foreign = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("autre-emetteur").subject("fabricant")
                        .issuedAt(now).expiresAt(now.plusSeconds(600))
                        .claim("roles", List.of("MANUFACTURER")).build())).getTokenValue();

        client.get().uri("/api/v1/products").headers(h -> h.setBearerAuth(foreign))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void corsPreflightFromAllowedOriginIsAccepted() {
        client.options().uri("/api/v1/products")
                .header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN)
                .expectHeader().value(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, v -> assertThat(v).contains("POST"));
    }

    @Test
    void corsPreflightFromUnknownOriginIsRejected() {
        client.options().uri("/api/v1/products")
                .header(HttpHeaders.ORIGIN, "http://site-malveillant.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @Test
    void traceIdIsPropagatedToUpstreamAndRequestIdIsReturned() {
        String token = login("auditeur", AUDITOR_PASSWORD);
        String traceparent = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";

        client.get().uri("/api/v1/products").headers(h -> h.setBearerAuth(token))
                .header("traceparent", traceparent)
                .header("X-Request-Id", "demo-request-0001")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Request-Id", "demo-request-0001");
        // Traçage distribué : même traceId, mais le span parent est désormais celui de la gateway
        String forwarded = UPSTREAM.last().traceparent();
        assertThat(forwarded).matches("00-4bf92f3577b34da6a3ce929d0e0e4736-[0-9a-f]{16}-01");
        assertThat(forwarded).isNotEqualTo(traceparent);
        assertThat(UPSTREAM.last().requestId()).isEqualTo("demo-request-0001");
    }

    @Test
    void requestIdIsGeneratedWhenAbsent() {
        client.get().uri("/public/passport/LOT-2026-002")
                .exchange()
                .expectHeader().value("X-Request-Id", id -> assertThat(id).matches("[0-9a-f-]{36}"));
        assertThat(UPSTREAM.last().requestId()).matches("[0-9a-f-]{36}");
    }

    @Test
    void unknownRouteIsDeniedAndHealthIsPublic() {
        client.get().uri("/admin").exchange().expectStatus().isUnauthorized();
        client.get().uri("/actuator/health").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }
}
