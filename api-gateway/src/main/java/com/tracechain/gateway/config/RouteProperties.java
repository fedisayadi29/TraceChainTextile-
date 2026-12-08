package com.tracechain.gateway.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Adresses des services amont (DNS Docker Compose en production).
 *
 * @param passportUri base du passport-service (PASSPORT_SERVICE_URI)
 */
@Validated
@ConfigurationProperties(prefix = "tracechain.routes")
public record RouteProperties(@NotBlank String passportUri) {
}
