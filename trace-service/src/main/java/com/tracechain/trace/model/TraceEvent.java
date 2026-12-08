package com.tracechain.trace.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Maillon immuable de la chaîne de traçabilité d'un lot. */
@Entity
@Table(name = "trace_event")
public class TraceEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "lot_id", nullable = false, updatable = false, length = 64)
    private String lotId;

    @Column(name = "sequence", nullable = false, updatable = false)
    private long sequence;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 32)
    private TraceEventType type;

    @Column(name = "payload", nullable = false, updatable = false, length = 4096)
    private String payload;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "previous_hash", nullable = false, updatable = false, length = 64)
    private String previousHash;

    @Column(name = "hash", nullable = false, updatable = false, length = 64)
    private String hash;

    /** Requis par JPA. */
    protected TraceEvent() {
    }

    public TraceEvent(String lotId, long sequence, TraceEventType type, String payload,
                      Instant recordedAt, String previousHash, String hash) {
        this.lotId = lotId;
        this.sequence = sequence;
        this.type = type;
        this.payload = payload;
        this.recordedAt = recordedAt;
        this.previousHash = previousHash;
        this.hash = hash;
    }

    public UUID getId() {
        return id;
    }

    public String getLotId() {
        return lotId;
    }

    public long getSequence() {
        return sequence;
    }

    public TraceEventType getType() {
        return type;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public String getPreviousHash() {
        return previousHash;
    }

    public String getHash() {
        return hash;
    }
}
