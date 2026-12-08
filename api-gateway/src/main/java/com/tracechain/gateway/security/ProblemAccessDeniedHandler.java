package com.tracechain.gateway.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** 403 : utilisateur authentifié mais rôle insuffisant pour cette méthode et ce chemin. */
@Component
public class ProblemAccessDeniedHandler implements ServerAccessDeniedHandler {

    private final ProblemResponses problems;

    public ProblemAccessDeniedHandler(ProblemResponses problems) {
        this.problems = problems;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, AccessDeniedException denied) {
        String detail = "rôle insuffisant pour " + exchange.getRequest().getMethod() + " "
                + exchange.getRequest().getPath().value() + " (écriture réservée à MANUFACTURER)";
        return problems.write(exchange, HttpStatus.FORBIDDEN, "Accès refusé", detail);
    }
}
