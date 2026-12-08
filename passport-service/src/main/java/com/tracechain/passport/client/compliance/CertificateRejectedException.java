package com.tracechain.passport.client.compliance;

/**
 * Refus métier du certificat par l'organisme (faute SOAP CERTIFICATE_EXPIRED ou
 * CERTIFICATE_NOT_FOUND, ou certificat révoqué) : 422. Ni rejoué, ni compté par le circuit breaker.
 */
public class CertificateRejectedException extends RuntimeException {

    private final String certificateId;
    private final String reason;

    public CertificateRejectedException(String certificateId, String reason, String message) {
        super(message);
        this.certificateId = certificateId;
        this.reason = reason;
    }

    public String certificateId() {
        return certificateId;
    }

    /** Code du refus : CERTIFICATE_EXPIRED, CERTIFICATE_NOT_FOUND ou CERTIFICATE_REVOKED. */
    public String reason() {
        return reason;
    }
}
