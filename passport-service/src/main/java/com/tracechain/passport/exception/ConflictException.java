package com.tracechain.passport.exception;

/** Conflit avec l'état actuel (doublon, ressource encore utilisée...) : 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
