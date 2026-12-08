package com.tracechain.compliance.repository;

import com.tracechain.compliance.model.Supplier;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplierRepository extends JpaRepository<Supplier, String> {

    /** Fournisseur et matières déclarées en une seule requête. */
    @EntityGraph(attributePaths = "materials")
    Optional<Supplier> findWithMaterialsBySupplierId(String supplierId);
}
