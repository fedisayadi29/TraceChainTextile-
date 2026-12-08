package com.tracechain.trace.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Tête de chaîne d'un lot : dernier maillon connu. Sa ligne est verrouillée pendant chaque
 * ajout, ce qui sérialise les écritures concurrentes sur un même lot.
 */
@Entity
@Table(name = "lot_chain")
public class LotChain {

    /** Séquence « avant le premier maillon » : le premier événement aura la séquence 0. */
    public static final long NO_EVENT_SEQUENCE = -1L;

    @Id
    @Column(name = "lot_id", length = 64)
    private String lotId;

    @Column(name = "last_sequence", nullable = false)
    private long lastSequence;

    @Column(name = "last_hash", nullable = false, length = 64)
    private String lastHash;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Requis par JPA. */
    protected LotChain() {
    }

    public String getLotId() {
        return lotId;
    }

    public long getLastSequence() {
        return lastSequence;
    }

    public String getLastHash() {
        return lastHash;
    }

    /** Déplace la tête sur le maillon qui vient d'être ajouté. */
    public void advanceTo(TraceEvent event) {
        this.lastSequence = event.getSequence();
        this.lastHash = event.getHash();
        this.updatedAt = event.getRecordedAt();
    }
}
