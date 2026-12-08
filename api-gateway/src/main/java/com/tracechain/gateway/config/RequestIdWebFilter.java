package com.tracechain.gateway.config;

import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Identifiant de corrélation : reprend l'en-tête X-Request-Id du client s'il est bien formé,
 * sinon en génère un ; le transmet au service amont et le renvoie au client. Journalise
 * chaque requête (méthode, chemin, statut, durée) sur la sortie standard. Les en-têtes de
 * traçage W3C (traceparent) sont transmis tels quels par la gateway.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdWebFilter implements WebFilter {

    public static final String HEADER = "X-Request-Id";
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");
    private static final Logger log = LoggerFactory.getLogger(RequestIdWebFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String incoming = exchange.getRequest().getHeaders().getFirst(HEADER);
        String requestId = incoming != null && VALID_ID.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
        ServerWebExchange withId = exchange.mutate()
                .request(request -> request.headers(headers -> headers.set(HEADER, requestId)))
                .build();
        withId.getResponse().getHeaders().set(HEADER, requestId);
        long start = System.nanoTime();
        return chain.filter(withId).doFinally(signal -> log.info("{} {} -> {} en {} ms [{}={}]",
                withId.getRequest().getMethod(), withId.getRequest().getPath().value(),
                withId.getResponse().getStatusCode(), (System.nanoTime() - start) / 1_000_000, HEADER, requestId));
    }
}
