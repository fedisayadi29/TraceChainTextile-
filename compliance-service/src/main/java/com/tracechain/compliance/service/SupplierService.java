package com.tracechain.compliance.service;

import com.tracechain.compliance.exception.SupplierNotFoundFault;
import com.tracechain.compliance.model.Supplier;
import com.tracechain.compliance.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Déclarations fournisseurs : fournisseur inconnu -> SUPPLIER_NOT_FOUND. */
@Service
public class SupplierService {

    private final SupplierRepository suppliers;

    public SupplierService(SupplierRepository suppliers) {
        this.suppliers = suppliers;
    }

    @Transactional(readOnly = true)
    public Supplier declaration(String supplierId) {
        return suppliers.findWithMaterialsBySupplierId(supplierId)
                .orElseThrow(() -> new SupplierNotFoundFault(supplierId));
    }
}
