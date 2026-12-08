package com.tracechain.compliance.ws;

import static org.springframework.ws.test.server.RequestCreators.withPayload;
import static org.springframework.ws.test.server.ResponseMatchers.clientOrSenderFault;
import static org.springframework.ws.test.server.ResponseMatchers.noFault;
import static org.springframework.ws.test.server.ResponseMatchers.validPayload;
import static org.springframework.ws.test.server.ResponseMatchers.xpath;

import java.io.StringReader;
import java.util.Map;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.ws.test.server.MockWebServiceClient;

/**
 * Requêtes SOAP réelles à travers le MessageDispatcher (validation XSD, endpoint, service,
 * H2 + Flyway, résolveur de fautes). Chaque réponse est validée contre le contrat partagé.
 */
@SpringBootTest
@Import(TestDatabase.FixedClock.class)
class ComplianceEndpointIntegrationTest {

    private static final String NS = "https://tracechain.example/compliance/v1";
    private static final Map<String, String> NAMESPACES = Map.of("c", NS);
    /** Le contrat lui-même, et non la copie embarquée dans le jar. */
    private static final Resource CONTRACT = new FileSystemResource("../contracts/soap/compliance.xsd");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        TestDatabase.register(registry);
    }

    @Autowired
    private ApplicationContext context;

    private MockWebServiceClient client;

    @BeforeEach
    void setUp() {
        client = MockWebServiceClient.createClient(context);
    }

    private static Source verify(String certificateId) {
        return xml("<VerifyCertificateRequest xmlns=\"" + NS + "\"><certificateId>" + certificateId
                + "</certificateId></VerifyCertificateRequest>");
    }

    private static Source supplier(String supplierId) {
        return xml("<GetSupplierDeclarationRequest xmlns=\"" + NS + "\"><supplierId>" + supplierId
                + "</supplierId></GetSupplierDeclarationRequest>");
    }

    private static Source xml(String xml) {
        return new StreamSource(new StringReader(xml));
    }

    @Test
    void validCertificateIsConfirmed() throws Exception {
        client.sendRequest(withPayload(verify("GOTS-2026-0001")))
                .andExpect(noFault())
                .andExpect(validPayload(CONTRACT))
                .andExpect(xpath("/c:VerifyCertificateResponse/c:valid", NAMESPACES).evaluatesTo("true"))
                .andExpect(xpath("/c:VerifyCertificateResponse/c:expiryDate", NAMESPACES).evaluatesTo("2027-06-30"));
    }

    @Test
    void revokedCertificateIsAnsweredWithValidFalse() throws Exception {
        client.sendRequest(withPayload(verify("GOTS-2024-0042")))
                .andExpect(noFault())
                .andExpect(validPayload(CONTRACT))
                .andExpect(xpath("/c:VerifyCertificateResponse/c:valid", NAMESPACES).evaluatesTo("false"));
    }

    @Test
    void expiredCertificateIsAClientFaultWithItsDetail() {
        client.sendRequest(withPayload(verify("OEKO-2023-0007")))
                .andExpect(clientOrSenderFault("certificat OEKO-2023-0007 expiré le 2025-12-31"))
                .andExpect(xpath("//c:VerifyCertificateFault/c:code", NAMESPACES).evaluatesTo("CERTIFICATE_EXPIRED"))
                .andExpect(xpath("//c:VerifyCertificateFault/c:reference", NAMESPACES).evaluatesTo("OEKO-2023-0007"));
    }

    @Test
    void unknownCertificateIsAClientFaultWithItsDetail() {
        client.sendRequest(withPayload(verify("FAKE-0000")))
                .andExpect(clientOrSenderFault())
                .andExpect(xpath("//c:VerifyCertificateFault/c:code", NAMESPACES).evaluatesTo("CERTIFICATE_NOT_FOUND"));
    }

    @Test
    void requestViolatingTheSchemaIsRejectedBeforeTheEndpoint() {
        // « ab » : minuscules et moins de 3 caractères, refusé par le XSD
        client.sendRequest(withPayload(verify("ab")))
                .andExpect(clientOrSenderFault());
    }

    @Test
    void supplierDeclarationListsTheDeclaredMaterials() throws Exception {
        client.sendRequest(withPayload(supplier("SUP-001")))
                .andExpect(noFault())
                .andExpect(validPayload(CONTRACT))
                .andExpect(xpath("/c:GetSupplierDeclarationResponse/c:supplierName", NAMESPACES).evaluatesTo("Filature du Sahel"))
                .andExpect(xpath("count(//c:material)", NAMESPACES).evaluatesTo(2))
                .andExpect(xpath("//c:material[1]/c:percentage", NAMESPACES).evaluatesTo(95.0));
    }

    @Test
    void unknownSupplierIsASupplierNotFoundFault() {
        client.sendRequest(withPayload(supplier("SUP-999")))
                .andExpect(clientOrSenderFault())
                .andExpect(xpath("//c:GetSupplierDeclarationFault/c:code", NAMESPACES).evaluatesTo("SUPPLIER_NOT_FOUND"));
    }
}
