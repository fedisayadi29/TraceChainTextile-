package com.tracechain.trace.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Paramètres métier du trace-service.
 *
 * @param payloadMaxLength taille maximale (en caractères) du payload JSON normalisé
 */
@Validated
@ConfigurationProperties(prefix = "trace")
public record TraceProperties(@Min(2) @Max(4096) int payloadMaxLength) {
}
