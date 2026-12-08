package com.tracechain.passport.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.ws.test.client.RequestMatchers.validPayload;
import static org.springframework.ws.test.client.ResponseCreators.withException;
import static org.springframework.ws.test.client.ResponseCreators.withPayload;
import static org.springframework.ws.test.client.ResponseCreators.withSoapEnvelope;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.tracechain.grpc.trace.v1.EventType;
import com.tracechain.passport.client.compliance.CertificateVerifier;
import com.tracechain.passport.dto.PassportResponse;
import com.tracechain.passport.service.PassportService;
import com.tracechain.passport.support.EmbeddedPostgresSupport;
import com.tracechain.passport.support.FakeTraceConfig;
import com.tracechain.passport.support.FakeTraceService;
import com.tracechain.passport.support.SoapFixtures;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.test.client.MockWebServiceServer;

/**
 * Bout en bout dans le passport-service : MockMvc -> services -> client gRPC (serveur
 * in-process simulant le trace-service) et client SOAP (MockWebServiceServer simulant le
 * compliance-service, requêtes validées contre le XSD du contrat) -> PostgreSQL réel.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestGrpcTransport
@Import(FakeTraceConfig.class)
@TestPropertySource(properties = "TRACE_GRPC_DEADLINE_MS=300")
class TraceabilityIntegrationTest extends EmbeddedPostgresSupport {

    private static final String CERT = "GOTS-2026-0001";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private FakeTraceService trace;
    @Autowired
    private WebServiceTemplate complianceTemplate;
    @Autowired
    private CircuitBreakerRegistry circuitBreakers;
    @Autowired
    private PassportService passportService;

    private MockWebServiceServer compliance;

    @BeforeEach
    void setUp() {
        trace.normal();
        circuitBreakers.circuitBreaker(CertificateVerifier.INSTANCE).reset();
        compliance = MockWebServiceServer.createServer(complianceTemplate);
    }

    @AfterEach
    void allSoapExpectationsMet() {
        compliance.verify();
    }

    /** Nouveau lot par test (base partagée) ; renvoie son identifiant. */
    private long createLot(String lotCode) throws Exception {
        String location = mvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lotCode\":\"" + lotCode + "\",\"productId\":1,\"quantity\":100,\"originCountry\":\"TN\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    private static String newLotCode() {
        return "LOT-2028-" + ThreadLocalRandom.current().nextInt(100_000, 999_999);
    }

    private static String operation(String type, String certificateId) {
        return "{\"type\":\"" + type + "\",\"site\":\"Atelier - Monastir\""
                + (certificateId == null ? "" : ",\"certificateId\":\"" + certificateId + "\"") + "}";
    }

    @Test
    void validCertificateIsVerifiedThenRecordedInTheChain() throws Exception {
        long lotId = createLot(newLotCode());
        compliance.expect(validPayload(SoapFixtures.COMPLIANCE_XSD)).andRespond(withPayload(SoapFixtures.validCertificate(CERT)));

        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                        .content(operation("WEAVING", CERT)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/lots/" + lotId + "/timeline"))
                .andExpect(jsonPath("$.certificateStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.sequence").value(0))
                .andExpect(jsonPath("$.hash").isString());

        assertThat(trace.events(lotId)).singleElement().satisfies(event -> {
            assertThat(event.getType()).isEqualTo(EventType.EVENT_TYPE_WEAVING);
            assertThat(event.getPayload()).contains("\"certificateStatus\":\"VERIFIED\"");
        });
    }

    @Test
    void expiredCertificateIs422AndNothingIsRecorded() throws Exception {
        long lotId = createLot(newLotCode());
        compliance.expect(validPayload(SoapFixtures.COMPLIANCE_XSD))
                .andRespond(withSoapEnvelope(SoapFixtures.faultEnvelope("CERTIFICATE_EXPIRED", "OEKO-2023-0007",
                        "certificat expiré le 2025-12-31")));

        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                        .content(operation("DYEING", "OEKO-2023-0007")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Certificat refusé"))
                .andExpect(jsonPath("$.reason").value("CERTIFICATE_EXPIRED"))
                .andExpect(jsonPath("$.certificateId").value("OEKO-2023-0007"));
        assertThat(trace.events(lotId)).isEmpty();
    }

    @Test
    void unknownCertificateIs422() throws Exception {
        long lotId = createLot(newLotCode());
        compliance.expect(validPayload(SoapFixtures.COMPLIANCE_XSD))
                .andRespond(withSoapEnvelope(SoapFixtures.faultEnvelope("CERTIFICATE_NOT_FOUND", "FAKE-0000", "certificat inconnu")));

        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                        .content(operation("SEWING", "FAKE-0000")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.reason").value("CERTIFICATE_NOT_FOUND"));
    }

    @Test
    void revokedCertificateIs422() throws Exception {
        long lotId = createLot(newLotCode());
        compliance.expect(validPayload(SoapFixtures.COMPLIANCE_XSD))
                .andRespond(withPayload(SoapFixtures.revokedCertificate("BCI-2026-0042")));

        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                        .content(operation("SEWING", "BCI-2026-0042")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.reason").value("CERTIFICATE_REVOKED"));
    }

    @Test
    void unreachableComplianceIsRetriedThenFallsBackWithoutError() throws Exception {
        long lotId = createLot(newLotCode());
        for (int attempt = 0; attempt < 3; attempt++) {
            compliance.expect(validPayload(SoapFixtures.COMPLIANCE_XSD))
                    .andRespond(withException(new IOException("Connection refused")));
        }

        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                        .content(operation("WEAVING", CERT)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.certificateStatus").value("CERTIFICATE_UNVERIFIED"));
        assertThat(trace.events(lotId)).singleElement()
                .satisfies(event -> assertThat(event.getPayload()).contains("CERTIFICATE_UNVERIFIED"));
    }

    @Test
    void unavailableTraceServiceIs503() throws Exception {
        long lotId = createLot(newLotCode());
        trace.unavailable();

        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                        .content(operation("WEAVING", null)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.grpcStatus").value("UNAVAILABLE"));
    }

    @Test
    void slowTraceServiceExceedsTheDeadlineAndIs504() throws Exception {
        long lotId = createLot(newLotCode());
        trace.slow(1_500);

        mvc.perform(get("/api/v1/lots/{id}/timeline", lotId))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.grpcStatus").value("DEADLINE_EXCEEDED"));
    }

    @Test
    void timelineAggregatesTheStreamAndIntegrityIsChecked() throws Exception {
        long lotId = createLot(newLotCode());
        for (String type : new String[] {"WEAVING", "DYEING", "SHIPPING"}) {
            mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                    .content(operation(type, null))).andExpect(status().isCreated());
        }

        mvc.perform(get("/api/v1/lots/{id}/timeline", lotId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(3))
                .andExpect(jsonPath("$.events[0].type").value("WEAVING"))
                .andExpect(jsonPath("$.events[0].payload.site").value("Atelier - Monastir"))
                .andExpect(jsonPath("$.events[1].previousHash").value(trace.events(lotId).get(0).getHash()));
        mvc.perform(get("/api/v1/lots/{id}/integrity", lotId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.checkedEvents").value(3));
        // L'opération SHIPPING a fait passer le lot au statut SHIPPED
        mvc.perform(get("/api/v1/lots/{id}", lotId)).andExpect(jsonPath("$.status").value("SHIPPED"));
    }

    @Test
    void lotWithoutEventsHasAnEmptyTimelineAndAValidChain() throws Exception {
        long lotId = createLot(newLotCode());

        mvc.perform(get("/api/v1/lots/{id}/timeline", lotId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(0));
        mvc.perform(get("/api/v1/lots/{id}/integrity", lotId))
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.checkedEvents").value(0));
    }

    @Test
    void passportAndQrCodeEncodeThePublicUrl() throws Exception {
        String lotCode = newLotCode();
        long lotId = createLot(lotCode);
        String expectedUrl = "http://localhost:3000/p/" + lotCode;

        mvc.perform(get("/api/v1/lots/{id}/passport", lotId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qrPayload").value(expectedUrl))
                .andExpect(jsonPath("$.product.reference").value("TSH-COT-001"));
        byte[] png = mvc.perform(get("/api/v1/lots/{id}/passport/qr", lotId))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();

        String decoded = new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(
                new BufferedImageLuminanceSource(ImageIO.read(new ByteArrayInputStream(png)))))).getText();
        assertThat(decoded).isEqualTo(expectedUrl);
    }

    /** D35 : consultations simultanées du passeport d'un nouveau lot, un seul passeport créé. */
    @Test
    void concurrentFirstPassportRequestsAllSucceedWithTheSamePassport() throws Exception {
        long lotId = createLot(newLotCode());
        int callers = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(callers);
        try {
            List<Future<PassportResponse>> results = new ArrayList<>();
            for (int i = 0; i < callers; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return passportService.passport(lotId);
                }));
            }
            start.countDown();
            List<PassportResponse> passports = new ArrayList<>();
            for (Future<PassportResponse> result : results) {
                passports.add(result.get(10, TimeUnit.SECONDS));
            }
            assertThat(passports).extracting(PassportResponse::generatedAt).containsOnly(passports.getFirst().generatedAt());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void recallMarksTheLotAddsARecallEventAndBlocksFurtherChanges() throws Exception {
        long lotId = createLot(newLotCode());
        String recall = "{\"reason\":\"Défaut de teinture détecté par la marque\"}";

        mvc.perform(post("/api/v1/lots/{id}/recall", lotId).contentType(MediaType.APPLICATION_JSON).content(recall))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/lots/" + lotId))
                .andExpect(jsonPath("$.lotId").value(lotId))
                .andExpect(jsonPath("$.reason").value("Défaut de teinture détecté par la marque"));
        mvc.perform(get("/api/v1/lots/{id}", lotId)).andExpect(jsonPath("$.status").value("RECALLED"));
        assertThat(trace.events(lotId)).singleElement()
                .satisfies(event -> assertThat(event.getType()).isEqualTo(EventType.EVENT_TYPE_RECALL));

        mvc.perform(post("/api/v1/lots/{id}/recall", lotId).contentType(MediaType.APPLICATION_JSON).content(recall))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                        .content(operation("SEWING", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("rappelé")));
    }

    @Test
    void publicPassportShowsStepsAndRecallWithoutInternalData() throws Exception {
        String lotCode = newLotCode();
        long lotId = createLot(lotCode);
        mvc.perform(post("/api/v1/lots/{id}/operations", lotId).contentType(MediaType.APPLICATION_JSON)
                .content(operation("WEAVING", null))).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/lots/{id}/recall", lotId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Fibres non conformes\"}")).andExpect(status().isCreated());

        mvc.perform(get("/api/v1/public/passport/{code}", lotCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lotCode").value(lotCode))
                .andExpect(jsonPath("$.productName").value("T-shirt coton biologique"))
                .andExpect(jsonPath("$.recalled").value(true))
                .andExpect(jsonPath("$.recallReason").value("Fibres non conformes"))
                .andExpect(jsonPath("$.steps[0].type").value("WEAVING"))
                .andExpect(jsonPath("$.steps[0].site").value("Atelier - Monastir"))
                .andExpect(jsonPath("$.steps[0].certificateStatus").value("NOT_PROVIDED"))
                .andExpect(jsonPath("$.steps[1].type").value("RECALL"))
                .andExpect(jsonPath("$.steps[0].hash").doesNotExist());
        mvc.perform(get("/api/v1/public/passport/{code}", "LOT-2099-999999"))
                .andExpect(status().isNotFound());
    }
}
