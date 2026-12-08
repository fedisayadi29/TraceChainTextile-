package com.tracechain.passport.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Statut du certificat associé à une opération. CERTIFICATE_UNVERIFIED : le compliance-service
 * était indisponible (repli du circuit breaker), l'opération a tout de même été enregistrée.
 */
@Schema(enumAsRef = true)
public enum CertificateStatus {
    NOT_PROVIDED,
    VERIFIED,
    CERTIFICATE_UNVERIFIED
}
