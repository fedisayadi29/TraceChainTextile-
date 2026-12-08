package com.tracechain.trace.exception;

/** Requête invalide (identifiant, type ou payload) : traduite en INVALID_ARGUMENT. */
public class InvalidTraceRequestException extends RuntimeException {

    public InvalidTraceRequestException(String message) {
        super(message);
    }
}
