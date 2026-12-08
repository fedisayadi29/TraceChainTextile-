package com.tracechain.compliance.exception;

import com.tracechain.soap.compliance.v1.ComplianceFaultDetail;
import com.tracechain.soap.compliance.v1.FaultCode;
import jakarta.xml.bind.JAXBElement;

/** Certificat inconnu de l'organisme : faute CERTIFICATE_NOT_FOUND de VerifyCertificate. */
public class CertificateNotFoundFault extends ComplianceFaultException {

    public CertificateNotFoundFault(String certificateId) {
        super(FaultCode.CERTIFICATE_NOT_FOUND, certificateId, "certificat " + certificateId + " inconnu de l'organisme");
    }

    @Override
    public JAXBElement<ComplianceFaultDetail> detailElement() {
        return FACTORY.createVerifyCertificateFault(detail());
    }
}
