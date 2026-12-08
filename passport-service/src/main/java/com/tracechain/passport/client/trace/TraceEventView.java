package com.tracechain.passport.client.trace;

import com.tracechain.passport.model.ChainEventType;
import java.time.Instant;

/** Maillon de la chaîne tel que vu par le passport-service (indépendant des classes protoc). */
public record TraceEventView(String eventId, ChainEventType type, String payload, Instant timestamp,
                             long sequence, String previousHash, String hash) {
}
