package com.tracechain.passport.client.compliance;

import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.support.interceptor.ClientInterceptor;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.transport.HeadersAwareSenderWebServiceConnection;
import org.springframework.ws.transport.context.TransportContext;
import org.springframework.ws.transport.context.TransportContextHolder;

/**
 * Propage le contexte de trace (en-tête W3C traceparent) dans la requête HTTP SOAP envoyée au
 * compliance-service : Spring WS n'instrumente pas WebServiceTemplate. Sans traceur (tests), ne
 * fait rien.
 */
@Component
public class TracePropagationInterceptor implements ClientInterceptor {

    private final ObjectProvider<Tracer> tracer;
    private final ObjectProvider<Propagator> propagator;

    public TracePropagationInterceptor(ObjectProvider<Tracer> tracer, ObjectProvider<Propagator> propagator) {
        this.tracer = tracer;
        this.propagator = propagator;
    }

    @Override
    public boolean handleRequest(MessageContext messageContext) {
        Tracer currentTracer = tracer.getIfAvailable();
        Propagator currentPropagator = propagator.getIfAvailable();
        TransportContext transport = TransportContextHolder.getTransportContext();
        if (currentTracer == null || currentPropagator == null || transport == null
                || !(transport.getConnection() instanceof HeadersAwareSenderWebServiceConnection connection)) {
            return true;
        }
        TraceContext context = currentTracer.currentTraceContext().context();
        if (context != null) {
            currentPropagator.inject(context, connection, (carrier, key, value) -> {
                try {
                    carrier.addRequestHeader(key, value);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
        return true;
    }

    @Override
    public boolean handleResponse(MessageContext messageContext) {
        return true;
    }

    @Override
    public boolean handleFault(MessageContext messageContext) {
        return true;
    }

    @Override
    public void afterCompletion(MessageContext messageContext, Exception ex) {
        // Rien à libérer : l'en-tête est porté par la requête elle-même
    }
}
