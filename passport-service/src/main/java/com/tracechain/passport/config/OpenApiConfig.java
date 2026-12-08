package com.tracechain.passport.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Métadonnées de la spécification générée par springdoc (/v3/api-docs), alignées sur
 * contracts/openapi/passport-v1.yaml : le JWT est vérifié par l'api-gateway, point d'entrée unique.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI passportOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TraceChain Textile - Passport API")
                        .version("1.0.0")
                        .description("API REST du passport-service : produits, lots, opérations de fabrication, "
                                + "passeport numérique de produit (DPP), QR code et rappels de lot."))
                .servers(List.of(new Server()
                        .url("http://localhost:8080")
                        .description("API Gateway (point d'entrée unique, JWT requis hors routes publiques)")))
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Jeton HS256 délivré par la gateway (POST /auth/token), rôles MANUFACTURER ou AUDITOR.")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
