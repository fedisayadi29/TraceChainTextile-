package com.tracechain.compliance.exception;

import com.tracechain.soap.compliance.v1.ComplianceFaultDetail;
import com.tracechain.soap.compliance.v1.FaultCode;
import com.tracechain.soap.compliance.v1.ObjectFactory;
import jakarta.xml.bind.JAXBElement;

/**
 * Faute métier du contrat : traduite en SOAP Fault (Client) dont l'élément detail porte un
 * ComplianceFaultDetail (code, référence, message), comme le déclare compliance.xsd.
 */
public abstract class ComplianceFaultException extends RuntimeException {

    protected static final ObjectFactory FACTORY = new ObjectFactory();

    private final FaultCode code;
    private final String reference;

    protected ComplianceFaultException(FaultCode code, String reference, String message) {
        super(message);
        this.code = code;
        this.reference = reference;
    }

    public FaultCode getCode() {
        return code;
    }

    public String getReference() {
        return reference;
    }

    /** Élément de détail de la faute, propre à l'opération (VerifyCertificateFault, ...). */
    public abstract JAXBElement<ComplianceFaultDetail> detailElement();

    protected ComplianceFaultDetail detail() {
        ComplianceFaultDetail detail = FACTORY.createComplianceFaultDetail();
        detail.setCode(code);
        detail.setReference(reference);
        detail.setMessage(getMessage());
        return detail;
    }
}
