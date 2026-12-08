package com.tracechain.passport.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Produit textile du référentiel (ex. « T-shirt coton biologique »). */
@Entity
@Table(name = "product")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference", nullable = false, unique = true, length = 30)
    private String reference;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "composition", nullable = false, length = 255)
    private String composition;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Requis par JPA. */
    protected Product() {
    }

    public Product(String reference, String name, String composition, Instant createdAt) {
        this.reference = reference;
        this.name = name;
        this.composition = composition;
        this.createdAt = createdAt;
    }

    /** Remplacement complet des attributs modifiables (sémantique PUT). */
    public void replaceWith(String newReference, String newName, String newComposition) {
        this.reference = newReference;
        this.name = newName;
        this.composition = newComposition;
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public String getName() {
        return name;
    }

    public String getComposition() {
        return composition;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
