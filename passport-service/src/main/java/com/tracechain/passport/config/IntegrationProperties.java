package com.tracechain.passport.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Paramètres des appels inter-services, alimentés par variables d'environnement et validés
 * au démarrage.
 */
@Validated
@ConfigurationProperties(prefix = "tracechain")
public record IntegrationProperties(@Valid @NotNull Trace trace,
                                    @Valid @NotNull Compliance compliance,
                                    @Valid @NotNull Passport passport) {

    /** @param deadline deadline gRPC de chaque appel (TRACE_GRPC_DEADLINE_MS) */
    public record Trace(@NotNull Duration deadline) {
    }

    /**
     * @param uri            point d'accès SOAP (COMPLIANCE_SOAP_URI)
     * @param connectTimeout délai d'établissement de la connexion
     * @param readTimeout    délai maximal d'attente de la réponse
     */
    public record Compliance(@NotBlank String uri, @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {
    }

    /** @param publicBaseUrl base de l'URL publique encodée dans le QR code (PUBLIC_PASSPORT_BASE_URL) */
    public record Passport(@NotBlank String publicBaseUrl) {
    }
}
