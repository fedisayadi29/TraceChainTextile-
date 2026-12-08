package com.tracechain.compliance.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Fournisseur et sa dernière déclaration de matières. */
@Entity
@Table(name = "supplier")
public class Supplier {

    @Id
    @Column(name = "supplier_id", length = 12)
    private String supplierId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 2)
    private String country;

    @Column(name = "declaration_date", nullable = false)
    private LocalDate declarationDate;

    @OneToMany(mappedBy = "supplier", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    private List<DeclaredMaterialEntry> materials = new ArrayList<>();

    /** Requis par JPA ; les fournisseurs sont créés par la migration Flyway V2. */
    protected Supplier() {
    }

    public String getSupplierId() {
        return supplierId;
    }

    public String getName() {
        return name;
    }

    public String getCountry() {
        return country;
    }

    public LocalDate getDeclarationDate() {
        return declarationDate;
    }

    public List<DeclaredMaterialEntry> getMaterials() {
        return List.copyOf(materials);
    }
}
