package com.tracechain.gateway.security;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 401 : jeton absent, invalide ou expiré. Réponse ProblemDetail + en-tête WWW-Authenticate
 * conforme à la RFC 6750 (error="invalid_token" quand un jeton a été présenté).
 */
@Component
public class ProblemAuthenticationEntryPoint implements ServerAuthenticationEntryPoint {

    private final ProblemResponses problems;

    public ProblemAuthenticationEntryPoint(ProblemResponses problems) {
        this.problems = problems;
    }

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException ex) {
        String detail;
        String challenge;
        if (ex instanceof OAuth2AuthenticationException) {
            boolean expired = ex.getMessage() != null && ex.getMessage().contains("expired");
            detail = expired ? "jeton expiré : demandez un nouveau jeton sur /auth/token"
                    : "jeton invalide (signature, émetteur ou format incorrect)";
            challenge = "Bearer error=\"invalid_token\", error_description=\"" + (expired ? "token expired" : "invalid token") + "\"";
        } else {
            detail = "authentification requise : fournissez un jeton Bearer obtenu sur /auth/token";
            challenge = "Bearer";
        }
        exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, challenge);
        return problems.write(exchange, HttpStatus.UNAUTHORIZED, "Non authentifié", detail);
    }
}
