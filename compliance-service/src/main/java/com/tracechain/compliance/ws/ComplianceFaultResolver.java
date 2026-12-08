package com.tracechain.compliance.ws;

import com.tracechain.compliance.exception.CertificateExpiredFault;
import com.tracechain.compliance.exception.CertificateNotFoundFault;
import com.tracechain.compliance.exception.ComplianceFaultException;
import com.tracechain.compliance.exception.SupplierNotFoundFault;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.oxm.Marshaller;
import org.springframework.ws.soap.SoapFault;
import org.springframework.ws.soap.server.endpoint.SoapFaultDefinition;
import org.springframework.ws.soap.server.endpoint.SoapFaultMappingExceptionResolver;

/**
 * Exceptions métier -> SOAP Fault « Client » (la requête est en cause, pas le serveur), le
 * message de l'exception devenant le faultstring. Le detail de la faute reçoit en plus
 * l'élément du contrat (VerifyCertificateFault ou GetSupplierDeclarationFault), que le client
 * désérialise pour connaître le motif exact (CERTIFICATE_EXPIRED, CERTIFICATE_NOT_FOUND...).
 */
public class ComplianceFaultResolver extends SoapFaultMappingExceptionResolver {

    private static final Logger log = LoggerFactory.getLogger(ComplianceFaultResolver.class);

    private final Marshaller marshaller;

    public ComplianceFaultResolver(Marshaller marshaller) {
        this.marshaller = marshaller;
        Properties mappings = new Properties();
        // « code,message,langue » : message vide = message de l'exception, rédigé en français
        String client = SoapFaultDefinition.CLIENT + ",,fr";
        mappings.setProperty(CertificateExpiredFault.class.getName(), client);
        mappings.setProperty(CertificateNotFoundFault.class.getName(), client);
        mappings.setProperty(SupplierNotFoundFault.class.getName(), client);
        setExceptionMappings(mappings);
        // Avant les résolveurs par défaut de Spring WS (qui produiraient une faute Server sans détail)
        setOrder(Ordered.HIGHEST_PRECEDENCE);
    }

    @Override
    protected void customizeFault(Object endpoint, Exception ex, SoapFault fault) {
        if (ex instanceof ComplianceFaultException complianceFault) {
            log.info("Faute SOAP {} pour {} : {}", complianceFault.getCode(), complianceFault.getReference(),
                    complianceFault.getMessage());
            try {
                marshaller.marshal(complianceFault.detailElement(), fault.addFaultDetail().getResult());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
