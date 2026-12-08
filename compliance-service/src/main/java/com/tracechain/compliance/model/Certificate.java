package com.tracechain.compliance.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Certificat délivré par un organisme (GOTS, OEKO-TEX...). Données de référence, en lecture seule. */
@Entity
@Table(name = "certificate")
public class Certificate {

    @Id
    @Column(name = "certificate_id", length = 40)
    private String certificateId;

    @Column(nullable = false, length = 120)
    private String issuer;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    /** Vrai si l'organisme a retiré le certificat avant son expiration. */
    @Column(nullable = false)
    private boolean revoked;

    /** Requis par JPA. */
    protected Certificate() {
    }

    public Certificate(String certificateId, String issuer, LocalDate expiryDate, boolean revoked) {
        this.certificateId = certificateId;
        this.issuer = issuer;
        this.expiryDate = expiryDate;
        this.revoked = revoked;
    }

    public String getCertificateId() {
        return certificateId;
    }

    public String getIssuer() {
        return issuer;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public boolean isRevoked() {
        return revoked;
    }

    /** Expiré : la date d'expiration est passée (le jour même reste valide). */
    public boolean isExpiredOn(LocalDate day) {
        return expiryDate.isBefore(day);
    }
}
