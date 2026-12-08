package com.tracechain.trace.exception;

import com.tracechain.trace.service.ChainVerification;

/**
 * Refus d'ajouter un maillon à une chaîne déjà corrompue (on ne chaîne pas sur un maillon
 * falsifié) : traduite en FAILED_PRECONDITION.
 */
public class ChainCorruptedException extends RuntimeException {

    public ChainCorruptedException(String lotId, ChainVerification verification) {
        super("chaîne du lot " + lotId + " corrompue au maillon "
                + verification.firstCorruptedIndex().orElse(-1) + " : " + verification.reason());
    }
}
