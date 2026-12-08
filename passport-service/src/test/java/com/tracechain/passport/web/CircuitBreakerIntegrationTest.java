package com.tracechain.passport.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.ws.test.client.RequestMatchers.anything;
import static org.springframework.ws.test.client.ResponseCreators.withException;

import com.tracechain.passport.support.EmbeddedPostgresSupport;
import com.tracechain.passport.support.FakeTraceConfig;
import java.io.IOException;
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
 * État du circuit breaker lu dans l'Actuator : CLOSED, puis OPEN après des pannes SOAP
 * répétées ; ensuite l'appel SOAP n'est plus tenté (repli immédiat). Fenêtre réduite et un
 * seul essai par appel pour un comptage simple.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestGrpcTransport
@Import(FakeTraceConfig.class)
@TestPropertySource(properties = {
        "resilience4j.circuitbreaker.instances.compliance.sliding-window-size=4",
        "resilience4j.circuitbreaker.instances.compliance.minimum-number-of-calls=4",
        "resilience4j.retry.instances.compliance.max-attempts=1"
})
class CircuitBreakerIntegrationTest extends EmbeddedPostgresSupport {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private WebServiceTemplate complianceTemplate;

    private void recordOperationExpectingFallback(String location) throws Exception {
        mvc.perform(post(location + "/operations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"QUALITY_CHECK\",\"site\":\"Labo qualité\",\"certificateId\":\"GOTS-2026-0001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.certificateStatus").value("CERTIFICATE_UNVERIFIED"));
    }

    @Test
    void breakerGoesFromClosedToOpenAndThenShortCircuits() throws Exception {
        MockWebServiceServer compliance = MockWebServiceServer.createServer(complianceTemplate);
        for (int call = 0; call < 4; call++) {
            compliance.expect(anything()).andRespond(withException(new IOException("Connection refused")));
        }
        String location = mvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lotCode\":\"LOT-2029-000002\",\"productId\":1,\"quantity\":10,\"originCountry\":\"TN\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");

        mvc.perform(get("/actuator/circuitbreakers"))
                .andExpect(jsonPath("$.circuitBreakers.compliance.state").value("CLOSED"));

        for (int call = 0; call < 4; call++) {
            recordOperationExpectingFallback(location);
        }
        mvc.perform(get("/actuator/circuitbreakers"))
                .andExpect(jsonPath("$.circuitBreakers.compliance.state").value("OPEN"))
                .andExpect(jsonPath("$.circuitBreakers.compliance.failureRate").value("100.0%"));

        // Disjoncteur ouvert : aucune 5e requête SOAP (le serveur simulé n'en attend que 4)
        recordOperationExpectingFallback(location);
        compliance.verify();
    }
}
