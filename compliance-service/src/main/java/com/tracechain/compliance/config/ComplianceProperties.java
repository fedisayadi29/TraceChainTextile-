package com.tracechain.compliance.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param latency lenteur simulée de chaque réponse SOAP (COMPLIANCE_LATENCY_MS, 0 par défaut) */
@ConfigurationProperties(prefix = "tracechain.compliance")
public record ComplianceProperties(Duration latency) {

    public ComplianceProperties {
        latency = latency == null || latency.isNegative() ? Duration.ZERO : latency;
    }
}
