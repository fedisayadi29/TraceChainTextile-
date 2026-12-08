package com.tracechain.trace.grpc;

import io.grpc.ForwardingServerCall;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.stereotype.Component;

/**
 * Journalise chaque appel gRPC : méthode, statut final et durée (sortie standard).
 * Ordre 0 : placé à l'extérieur de l'intercepteur de gestion des exceptions de Spring gRPC
 * (ordre 1), sinon les statuts d'erreur produits par {@link GrpcExceptionAdvice} ne
 * repasseraient pas par cet intercepteur.
 */
@Component
@GlobalServerInterceptor
@Order(0)
public class LoggingServerInterceptor implements ServerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(LoggingServerInterceptor.class);

    @Override
    public <Q, R> ServerCall.Listener<Q> interceptCall(ServerCall<Q, R> call, Metadata headers,
                                                       ServerCallHandler<Q, R> next) {
        String method = call.getMethodDescriptor().getFullMethodName();
        long start = System.nanoTime();
        ServerCall<Q, R> loggingCall = new ForwardingServerCall.SimpleForwardingServerCall<>(call) {
            @Override
            public void close(Status status, Metadata trailers) {
                long millis = (System.nanoTime() - start) / 1_000_000;
                if (status.isOk()) {
                    log.info("gRPC {} -> OK en {} ms", method, millis);
                } else {
                    log.warn("gRPC {} -> {} en {} ms : {}", method, status.getCode(), millis, status.getDescription());
                }
                super.close(status, trailers);
            }
        };
        return next.startCall(loggingCall, headers);
    }
}
