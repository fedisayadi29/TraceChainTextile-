package com.tracechain.passport.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** Lot de production d'un produit, identifié par un code unique (ex. LOT-2026-001). */
@Entity
@Table(name = "lot")
public class Lot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lot_code", nullable = false, unique = true, length = 20, updatable = false)
    private String lotCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "origin_country", nullable = false, length = 2)
    private String originCountry;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LotStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Requis par JPA. */
    protected Lot() {
    }

    /** Un nouveau lot démarre toujours au statut IN_PRODUCTION. */
    public Lot(String lotCode, Product product, int quantity, String originCountry, Instant createdAt) {
        this.lotCode = lotCode;
        this.product = product;
        this.quantity = quantity;
        this.originCountry = originCountry;
        this.status = LotStatus.IN_PRODUCTION;
        this.createdAt = createdAt;
    }

    /** Une opération SHIPPING fait passer un lot en production au statut SHIPPED. */
    public void markShipped() {
        if (status == LotStatus.IN_PRODUCTION) {
            status = LotStatus.SHIPPED;
        }
    }

    /**
     * Rappel du lot : possible depuis IN_PRODUCTION ou SHIPPED, une seule fois.
     *
     * @throws IllegalStateException si le lot est déjà rappelé
     */
    public void recall() {
        if (status == LotStatus.RECALLED) {
            throw new IllegalStateException("le lot " + lotCode + " est déjà rappelé");
        }
        status = LotStatus.RECALLED;
    }

    public boolean isRecalled() {
        return status == LotStatus.RECALLED;
    }

    public Long getId() {
        return id;
    }

    public String getLotCode() {
        return lotCode;
    }

    public Product getProduct() {
        return product;
    }

    public int getQuantity() {
        return quantity;
    }

    public String getOriginCountry() {
        return originCountry;
    }

    public LotStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
