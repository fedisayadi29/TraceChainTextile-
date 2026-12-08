package com.tracechain.gateway.security;

import com.tracechain.gateway.security.AccessPolicy.Access;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authorization.ReactiveAuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.server.authorization.AuthorizationContext;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Applique {@link AccessPolicy} : la requête est accordée si la route est publique, ou si
 * l'utilisateur authentifié possède un des rôles exigés. Un refus sans authentification
 * devient 401, un refus avec authentification devient 403 (traduction de Spring Security).
 */
@Component
public class RoleAuthorizationManager implements ReactiveAuthorizationManager<AuthorizationContext> {

    @Override
    public Mono<AuthorizationResult> authorize(Mono<Authentication> authentication, AuthorizationContext context) {
        ServerHttpRequest request = context.getExchange().getRequest();
        Access access = AccessPolicy.requiredAccess(request.getMethod(), request.getPath().pathWithinApplication().value());
        if (access == Access.PUBLIC) {
            return Mono.just(new AuthorizationDecision(true));
        }
        return authentication
                .filter(Authentication::isAuthenticated)
                .map(auth -> new AuthorizationDecision(auth.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch(authority -> grants(access, authority))))
                .cast(AuthorizationResult.class)
                .defaultIfEmpty(new AuthorizationDecision(false));
    }

    private static boolean grants(Access access, String authority) {
        for (Role role : Role.values()) {
            if (role.authority().equals(authority) && access.allows(role)) {
                return true;
            }
        }
        return false;
    }
}
