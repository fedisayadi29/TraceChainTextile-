package com.tracechain.compliance.ws;

import java.time.Duration;
import org.springframework.ws.context.MessageContext;
import org.springframework.ws.server.EndpointInterceptor;

/**
 * Lenteur simulée de l'organisme (COMPLIANCE_LATENCY_MS) : chaque requête SOAP attend ce délai
 * avant traitement. Sert à démontrer les timeouts et le repli du passport-service.
 */
public class LatencyInterceptor implements EndpointInterceptor {

    private final Duration latency;

    public LatencyInterceptor(Duration latency) {
        this.latency = latency;
    }

    @Override
    public boolean handleRequest(MessageContext messageContext, Object endpoint) throws InterruptedException {
        if (!latency.isZero()) {
            Thread.sleep(latency);
        }
        return true;
    }

    @Override
    public boolean handleResponse(MessageContext messageContext, Object endpoint) {
        return true;
    }

    @Override
    public boolean handleFault(MessageContext messageContext, Object endpoint) {
        return true;
    }

    @Override
    public void afterCompletion(MessageContext messageContext, Object endpoint, Exception ex) {
        // Rien à libérer : l'attente a déjà eu lieu dans handleRequest
    }
}
