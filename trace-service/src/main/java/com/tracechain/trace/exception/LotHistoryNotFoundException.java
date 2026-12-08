package com.tracechain.trace.exception;

/** Aucun événement enregistré pour ce lot : traduite en NOT_FOUND. */
public class LotHistoryNotFoundException extends RuntimeException {

    public LotHistoryNotFoundException(String lotId) {
        super("aucun événement de traçabilité pour le lot " + lotId);
    }
}
