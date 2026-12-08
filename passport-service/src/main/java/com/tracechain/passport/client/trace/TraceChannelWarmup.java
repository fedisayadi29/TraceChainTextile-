package com.tracechain.passport.client.trace;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Préchauffage du canal gRPC vers le trace-service. Sans lui, le premier appel métier paie
 * l'ouverture de la connexion (plus d'une seconde) et le démarrage à froid du serveur : la
 * deadline de 2 s expirait alors que l'événement était enregistré. Un VerifyChain sur un lot
 * inexistant ("0") ouvre la connexion avant que le service n'accepte du trafic, sans effet de bord.
 */
@Component
public class TraceChannelWarmup {

    private static final Logger log = LoggerFactory.getLogger(TraceChannelWarmup.class);
    private static final long WARMUP_LOT_ID = 0L;

    private final TraceClient traceClient;

    public TraceChannelWarmup(TraceClient traceClient) {
        this.traceClient = traceClient;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        long start = System.nanoTime();
        try {
            traceClient.verify(WARMUP_LOT_ID);
            log.info("Canal gRPC trace-service prêt en {} ms", (System.nanoTime() - start) / 1_000_000);
        } catch (TraceCallException e) {
            // Le trace-service peut être absent au démarrage : le canal se reconnectera seul
            log.warn("Préchauffage du canal gRPC trace-service sans réponse : {}", e.code());
        }
    }
}
