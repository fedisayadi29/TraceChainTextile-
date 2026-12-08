package com.tracechain.passport.client.trace;

import io.grpc.Status;

/** Échec d'un appel gRPC vers le trace-service ; le statut est traduit en code HTTP par l'advice REST. */
public class TraceCallException extends RuntimeException {

    private final Status.Code code;

    public TraceCallException(Status.Code code, String description, Throwable cause) {
        super("trace-service : " + code + (description == null ? "" : " - " + description), cause);
        this.code = code;
    }

    public Status.Code code() {
        return code;
    }
}
