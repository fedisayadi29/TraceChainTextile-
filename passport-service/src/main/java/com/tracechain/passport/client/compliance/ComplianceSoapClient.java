package com.tracechain.passport.client.compliance;

import com.tracechain.soap.compliance.v1.ComplianceFaultDetail;
import com.tracechain.soap.compliance.v1.VerifyCertificateRequest;
import com.tracechain.soap.compliance.v1.VerifyCertificateResponse;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import jakarta.xml.bind.JAXBElement;
import java.time.LocalDate;
import java.util.Iterator;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.SoapFaultDetail;
import org.springframework.ws.soap.SoapFaultDetailElement;
import org.springframework.ws.soap.client.SoapFaultClientException;

/**
 * Appel SOAP brut VerifyCertificate (WebServiceTemplate, classes JAXB générées depuis le XSD).
 * Les fautes métier deviennent {@link CertificateRejectedException} ; une faute sans détail
 * exploitable devient {@link ComplianceTechnicalException}.
 */
@Component
public class ComplianceSoapClient {

    private final WebServiceTemplate template;
    private final Jaxb2Marshaller marshaller;
    private final ObservationRegistry observationRegistry;

    public ComplianceSoapClient(WebServiceTemplate complianceTemplate, Jaxb2Marshaller complianceMarshaller,
                                ObservationRegistry observationRegistry) {
        this.template = complianceTemplate;
        this.marshaller = complianceMarshaller;
        this.observationRegistry = observationRegistry;
    }

    /** @param valid faux si le certificat est connu, non expiré, mais révoqué */
    public record CertificateCheck(boolean valid, String issuer, LocalDate expiryDate) {
    }

    /**
     * Chaque tentative est un span client « soap VerifyCertificate » (visible dans Zipkin, même
     * en échec) ; le traceparent de ce span est injecté dans la requête HTTP.
     */
    public CertificateCheck verify(String certificateId) {
        return Observation.createNotStarted("tracechain.soap.client", observationRegistry)
                .contextualName("soap VerifyCertificate")
                .lowCardinalityKeyValue("soap.operation", "VerifyCertificate")
                .highCardinalityKeyValue("certificate.id", certificateId)
                .observe(() -> callVerifyCertificate(certificateId));
    }

    private CertificateCheck callVerifyCertificate(String certificateId) {
        VerifyCertificateRequest request = new VerifyCertificateRequest();
        request.setCertificateId(certificateId);
        try {
            VerifyCertificateResponse response = (VerifyCertificateResponse) template.marshalSendAndReceive(request);
            return new CertificateCheck(response.isValid(), response.getIssuer(),
                    response.getExpiryDate().toGregorianCalendar().toZonedDateTime().toLocalDate());
        } catch (SoapFaultClientException fault) {
            throw translate(certificateId, fault);
        }
    }

    private RuntimeException translate(String certificateId, SoapFaultClientException fault) {
        ComplianceFaultDetail detail = faultDetail(fault);
        if (detail == null) {
            return new ComplianceTechnicalException("faute SOAP sans détail métier : " + fault.getFaultStringOrReason(), fault);
        }
        return new CertificateRejectedException(certificateId, detail.getCode().value(), detail.getMessage());
    }

    /** Lit le ComplianceFaultDetail transporté dans l'élément detail de la faute, s'il existe. */
    private ComplianceFaultDetail faultDetail(SoapFaultClientException fault) {
        SoapFaultDetail detail = fault.getSoapFault().getFaultDetail();
        if (detail == null) {
            return null;
        }
        Iterator<SoapFaultDetailElement> entries = detail.getDetailEntries();
        while (entries.hasNext()) {
            Object unmarshalled = marshaller.unmarshal(entries.next().getSource());
            Object value = unmarshalled instanceof JAXBElement<?> element ? element.getValue() : unmarshalled;
            if (value instanceof ComplianceFaultDetail complianceDetail) {
                return complianceDetail;
            }
        }
        return null;
    }
}
