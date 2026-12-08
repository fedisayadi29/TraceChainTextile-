package com.tracechain.compliance.ws;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Étape 3 du contract-first : le WSDL est généré depuis le XSD et servi sur /ws/compliance.wsdl. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestDatabase.FixedClock.class)
class WsdlPublicationTest {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        TestDatabase.register(registry);
    }

    @LocalServerPort
    private int port;

    private HttpResponse<String> get(String path) throws Exception {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(5)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void wsdlDeclaresBothOperationsTheirFaultsAndTheCallerAddress() throws Exception {
        HttpResponse<String> response = get("/ws/compliance.wsdl");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("<wsdl:operation name=\"VerifyCertificate\">")
                .contains("<wsdl:operation name=\"GetSupplierDeclaration\">")
                .contains("<wsdl:fault message=\"tns:VerifyCertificateFault\"")
                .contains("<wsdl:fault message=\"tns:GetSupplierDeclarationFault\"")
                .contains("location=\"http://localhost:" + port + "/ws\"");
    }

    /** Format réel sur le réseau, tel que le reçoit le WebServiceTemplate du passport-service. */
    @Test
    void soapOverHttpReturnsAClientFaultCarryingTheContractDetail() throws Exception {
        String envelope = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "xmlns:c=\"https://tracechain.example/compliance/v1\"><soapenv:Body><c:VerifyCertificateRequest>"
                + "<c:certificateId>OEKO-2023-0007</c:certificateId></c:VerifyCertificateRequest></soapenv:Body></soapenv:Envelope>";
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ws"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", "\"\"")
                .POST(HttpRequest.BodyPublishers.ofString(envelope)).build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(500);
        // Préfixes d'espaces de noms choisis par le serveur : on vérifie les valeurs, pas les préfixes
        assertThat(response.body())
                .containsPattern("<faultcode>[A-Za-z-]+:Client</faultcode>")
                .contains("xml:lang=\"fr\">certificat OEKO-2023-0007 expiré le 2025-12-31</faultstring>")
                .containsPattern("VerifyCertificateFault xmlns(:\\w+)?=\"https://tracechain.example/compliance/v1\"")
                .containsPattern(">CERTIFICATE_EXPIRED<");
    }

    @Test
    void healthIsUp() throws Exception {
        HttpResponse<String> response = get("/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"UP\"");
    }
}
