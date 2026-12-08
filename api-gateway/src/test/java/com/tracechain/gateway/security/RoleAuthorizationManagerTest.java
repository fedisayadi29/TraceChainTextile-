package com.tracechain.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import reactor.core.publisher.Mono;

class RoleAuthorizationManagerTest {

    private final RoleAuthorizationManager manager = new RoleAuthorizationManager();

    private boolean granted(MockServerHttpRequest request, Mono<Authentication> authentication) {
        AuthorizationResult result = manager.authorize(authentication,
                new AuthorizationContext(MockServerWebExchange.from(request))).block();
        return result != null && result.isGranted();
    }

    private static Mono<Authentication> user(Role role) {
        TestingAuthenticationToken token = new TestingAuthenticationToken("demo", "n/a", role.authority());
        token.setAuthenticated(true);
        return Mono.just(token);
    }

    @Test
    void auditorCanReadButNotWrite() {
        assertThat(granted(MockServerHttpRequest.get("/api/v1/lots/1/integrity").build(), user(Role.AUDITOR))).isTrue();
        assertThat(granted(MockServerHttpRequest.post("/api/v1/products").build(), user(Role.AUDITOR))).isFalse();
    }

    @Test
    void manufacturerCanReadAndWrite() {
        assertThat(granted(MockServerHttpRequest.get("/api/v1/products").build(), user(Role.MANUFACTURER))).isTrue();
        assertThat(granted(MockServerHttpRequest.delete("/api/v1/products/3").build(), user(Role.MANUFACTURER))).isTrue();
    }

    @Test
    void anonymousIsDeniedOnProtectedRoutesButAllowedOnPublicOnes() {
        assertThat(granted(MockServerHttpRequest.get("/api/v1/products").build(), Mono.empty())).isFalse();
        assertThat(granted(MockServerHttpRequest.get("/public/passport/LOT-2026-001").build(), Mono.empty())).isTrue();
    }

    @Test
    void unknownRoleGrantsNothing() {
        TestingAuthenticationToken stranger = new TestingAuthenticationToken("x", "n/a", "ROLE_ADMIN");
        stranger.setAuthenticated(true);

        assertThat(granted(MockServerHttpRequest.get("/api/v1/products").build(), Mono.just(stranger))).isFalse();
    }
}
