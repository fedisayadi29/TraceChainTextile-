package com.tracechain.compliance.exception;

import com.tracechain.soap.compliance.v1.ComplianceFaultDetail;
import com.tracechain.soap.compliance.v1.FaultCode;
import jakarta.xml.bind.JAXBElement;
import java.time.LocalDate;

/** Certificat connu mais expiré : faute CERTIFICATE_EXPIRED de VerifyCertificate. */
public class CertificateExpiredFault extends ComplianceFaultException {

    public CertificateExpiredFault(String certificateId, LocalDate expiryDate) {
        super(FaultCode.CERTIFICATE_EXPIRED, certificateId, "certificat " + certificateId + " expiré le " + expiryDate);
    }

    @Override
    public JAXBElement<ComplianceFaultDetail> detailElement() {
        return FACTORY.createVerifyCertificateFault(detail());
    }
}
