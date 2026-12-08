package com.tracechain.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

/**
 * Routes vers le passport-service (API, passeport public, documentation OpenAPI). L'accès
 * (public, lecture, écriture) est décidé en amont
 * par la chaîne de sécurité ; les routes ne font que transmettre.
 */
@Configuration(proxyBeanMethods = false)
public class RouteConfig {

    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder, RouteProperties properties) {
        String passport = properties.passportUri();
        return builder.routes()
                // URL courte encodée dans le QR code : /public/passport/{lotCode}
                .route("passport-public", route -> route
                        .path("/public/passport/**").and().method(HttpMethod.GET)
                        .filters(filter -> filter.rewritePath("/public/passport/(?<lotCode>.*)",
                                "/api/v1/public/passport/${lotCode}"))
                        .uri(passport))
                .route("passport-api", route -> route
                        .path("/api/v1/**")
                        .uri(passport))
                // Swagger UI et spécification OpenAPI du passport-service (lecture seule)
                .route("passport-docs", route -> route
                        .path("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**")
                        .and().method(HttpMethod.GET)
                        .uri(passport))
                .build();
    }
}
