package com.tracechain.passport.client.compliance;

/**
 * Faute SOAP sans détail métier exploitable (erreur côté serveur) : traitée comme une panne
 * technique, donc rejouée, comptée par le circuit breaker et soumise au repli.
 */
public class ComplianceTechnicalException extends RuntimeException {

    public ComplianceTechnicalException(String message, Throwable cause) {
        super(message, cause);
    }
}
