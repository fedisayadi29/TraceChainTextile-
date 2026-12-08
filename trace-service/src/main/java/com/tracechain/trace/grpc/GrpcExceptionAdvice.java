package com.tracechain.trace.grpc;

import com.tracechain.trace.exception.ChainCorruptedException;
import com.tracechain.trace.exception.InvalidTraceRequestException;
import com.tracechain.trace.exception.LotHistoryNotFoundException;
import io.grpc.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.grpc.server.advice.GrpcAdvice;
import org.springframework.grpc.server.advice.GrpcExceptionHandler;

/** Traduction centralisée des exceptions en statuts gRPC (équivalent gRPC d'un @RestControllerAdvice). */
@GrpcAdvice
public class GrpcExceptionAdvice {

    private static final Logger log = LoggerFactory.getLogger(GrpcExceptionAdvice.class);

    @GrpcExceptionHandler(InvalidTraceRequestException.class)
    public Status invalidArgument(InvalidTraceRequestException e) {
        return Status.INVALID_ARGUMENT.withDescription(e.getMessage());
    }

    @GrpcExceptionHandler(LotHistoryNotFoundException.class)
    public Status notFound(LotHistoryNotFoundException e) {
        return Status.NOT_FOUND.withDescription(e.getMessage());
    }

    @GrpcExceptionHandler(ChainCorruptedException.class)
    public Status failedPrecondition(ChainCorruptedException e) {
        return Status.FAILED_PRECONDITION.withDescription(e.getMessage());
    }

    /** Toute autre erreur : INTERNAL, sans divulguer le détail technique au client. */
    @GrpcExceptionHandler(Exception.class)
    public Status internal(Exception e) {
        log.error("Erreur inattendue pendant un appel gRPC", e);
        return Status.INTERNAL.withDescription("erreur interne du trace-service");
    }
}
