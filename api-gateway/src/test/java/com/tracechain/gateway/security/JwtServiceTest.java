package com.tracechain.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tracechain.gateway.config.GatewaySecurityProperties;
import com.tracechain.gateway.config.SecurityConfig;
import com.tracechain.gateway.support.TestSecrets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

/** Génération et validation des jetons, avec la configuration réelle des beans. */
class JwtServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final SecurityConfig config = new SecurityConfig();

    private static GatewaySecurityProperties properties(String secret) {
        return new GatewaySecurityProperties(
                new GatewaySecurityProperties.Jwt(secret, Duration.ofMinutes(60), "tracechain-gateway", Duration.ofSeconds(5)),
                List.of(new GatewaySecurityProperties.DemoUser("fabricant", "hash-inutilise", Role.MANUFACTURER)),
                new GatewaySecurityProperties.Cors(List.of("http://localhost:3000")));
    }

    private JwtService service(GatewaySecurityProperties properties, Clock clock) {
        return new JwtService(config.jwtEncoder(config.jwtSigningKey(properties)), properties, clock);
    }

    private ReactiveJwtDecoder decoder(GatewaySecurityProperties properties, Clock clock) {
        return config.jwtDecoder(config.jwtSigningKey(properties), properties, clock);
    }

    @Test
    void issuedTokenCarriesSubjectRoleIssuerAndExpiry() {
        GatewaySecurityProperties props = properties(TestSecrets.randomBase64Key(48));
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        JwtService.IssuedToken issued = service(props, clock).issue("fabricant", Role.MANUFACTURER);
        Jwt jwt = decoder(props, clock).decode(issued.token()).block();

        assertThat(issued.expiresIn()).isEqualTo(3600);
        assertThat(jwt.getSubject()).isEqualTo("fabricant");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("MANUFACTURER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("tracechain-gateway");
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(jwt.getHeaders()).containsEntry("alg", "HS256");
    }

    @Test
    void expiredTokenIsRejected() {
        GatewaySecurityProperties props = properties(TestSecrets.randomBase64Key(48));
        String token = service(props, Clock.fixed(NOW, ZoneOffset.UTC)).issue("auditeur", Role.AUDITOR).token();
        Clock twoHoursLater = Clock.fixed(NOW.plus(Duration.ofHours(2)), ZoneOffset.UTC);

        assertThatThrownBy(() -> decoder(props, twoHoursLater).decode(token).block())
                .isInstanceOf(JwtValidationException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        String forged = service(properties(TestSecrets.randomBase64Key(48)), clock).issue("pirate", Role.MANUFACTURER).token();

        assertThatThrownBy(() -> decoder(properties(TestSecrets.randomBase64Key(48)), clock).decode(forged).block())
                .isInstanceOf(BadJwtException.class)
                .rootCause().hasMessageContaining("Invalid signature");
    }

    @Test
    void secretShorterThan256BitsIsRefusedAtStartup() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);

        assertThatThrownBy(() -> JwtKeys.hs256(shortKey))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 minimum");
        assertThatThrownBy(() -> JwtKeys.hs256("pas du base64 !"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("base64");
    }
}
