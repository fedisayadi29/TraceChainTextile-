package com.tracechain.compliance.exception;

import com.tracechain.soap.compliance.v1.ComplianceFaultDetail;
import com.tracechain.soap.compliance.v1.FaultCode;
import jakarta.xml.bind.JAXBElement;

/** Fournisseur sans déclaration : faute SUPPLIER_NOT_FOUND de GetSupplierDeclaration. */
public class SupplierNotFoundFault extends ComplianceFaultException {

    public SupplierNotFoundFault(String supplierId) {
        super(FaultCode.SUPPLIER_NOT_FOUND, supplierId, "aucune déclaration pour le fournisseur " + supplierId);
    }

    @Override
    public JAXBElement<ComplianceFaultDetail> detailElement() {
        return FACTORY.createGetSupplierDeclarationFault(detail());
    }
}
