package com.tracechain.passport.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Passeport numérique d'un lot : URL publique encodée dans le QR code. Généré à la première
 * consultation (endpoints /passport et /passport/qr, phase 6).
 */
@Entity
@Table(name = "passport")
public class Passport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id", nullable = false, unique = true, updatable = false)
    private Lot lot;

    @Column(name = "qr_payload", nullable = false, length = 512)
    private String qrPayload;

    @Column(name = "generated_at", nullable = false, updatable = false)
    private Instant generatedAt;

    /** Requis par JPA. La création passe par PassportRepository.insertIfAbsent (idempotente). */
    protected Passport() {
    }

    public Long getId() {
        return id;
    }

    public Lot getLot() {
        return lot;
    }

    public String getQrPayload() {
        return qrPayload;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }
}
