package com.tracechain.passport.support;

import java.io.StringReader;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

/** Réponses SOAP du compliance-service simulé, conformes à contracts/soap/compliance.xsd. */
public final class SoapFixtures {

    private static final String NS = "https://tracechain.example/compliance/v1";

    /** Le contrat lui-même : chaque requête envoyée par le client est validée contre le XSD. */
    public static final Resource COMPLIANCE_XSD = new FileSystemResource("../contracts/soap/compliance.xsd");

    private SoapFixtures() {
    }

    public static Source validCertificate(String certificateId) {
        return xml("<VerifyCertificateResponse xmlns=\"" + NS + "\"><certificateId>" + certificateId
                + "</certificateId><valid>true</valid><issuer>Organisme de certification simulé</issuer>"
                + "<expiryDate>2027-06-30</expiryDate></VerifyCertificateResponse>");
    }

    public static Source revokedCertificate(String certificateId) {
        return xml("<VerifyCertificateResponse xmlns=\"" + NS + "\"><certificateId>" + certificateId
                + "</certificateId><valid>false</valid><issuer>Organisme de certification simulé</issuer>"
                + "<expiryDate>2027-06-30</expiryDate></VerifyCertificateResponse>");
    }

    /** Enveloppe SOAP 1.1 complète portant une faute métier avec son détail VerifyCertificateFault. */
    public static Source faultEnvelope(String code, String certificateId, String message) {
        return xml("<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body><soap:Fault>"
                + "<faultcode>soap:Client</faultcode><faultstring>" + message + "</faultstring><detail>"
                + "<VerifyCertificateFault xmlns=\"" + NS + "\"><code>" + code + "</code><reference>" + certificateId
                + "</reference><message>" + message + "</message></VerifyCertificateFault>"
                + "</detail></soap:Fault></soap:Body></soap:Envelope>");
    }

    private static Source xml(String xml) {
        return new StreamSource(new StringReader(xml));
    }
}
