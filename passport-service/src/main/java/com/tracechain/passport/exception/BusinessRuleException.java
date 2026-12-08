package com.tracechain.passport.exception;

/** Requête bien formée mais refusée par une règle métier (ex. produit référencé inexistant) : 422. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
