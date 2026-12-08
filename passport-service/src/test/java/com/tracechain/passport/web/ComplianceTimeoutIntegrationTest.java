package com.tracechain.passport.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import com.tracechain.passport.support.EmbeddedPostgresSupport;
import com.tracechain.passport.support.FakeTraceConfig;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Vrai timeout de lecture : un serveur HTTP réel répond trop lentement ; chaque tentative
 * SOAP expire, les 3 tentatives sont faites, puis le repli CERTIFICATE_UNVERIFIED s'applique.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestGrpcTransport
@Import(FakeTraceConfig.class)
class ComplianceTimeoutIntegrationTest extends EmbeddedPostgresSupport {

    private static final AtomicInteger SOAP_REQUESTS = new AtomicInteger();
    private static final HttpServer SLOW_COMPLIANCE = startSlowServer();

    /** Répond après 1,5 s, au-delà du timeout de lecture configuré pour ce test (500 ms). */
    private static HttpServer startSlowServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/ws", exchange -> {
                SOAP_REQUESTS.incrementAndGet();
                try {
                    Thread.sleep(1_500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                exchange.sendResponseHeaders(500, -1);
                exchange.close();
            });
            // Un thread par requête : chaque tentative est comptée dès son arrivée, même si la
            // précédente est encore en attente côté serveur
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Propriétés cibles (et non les variables COMPLIANCE_*) : une variable déjà enregistrée par
     * la classe de base ne serait pas remplacée par une nouvelle déclaration ici.
     */
    @DynamicPropertySource
    static void slowCompliance(DynamicPropertyRegistry registry) {
        registry.add("tracechain.compliance.uri", () -> "http://127.0.0.1:" + SLOW_COMPLIANCE.getAddress().getPort() + "/ws");
        registry.add("tracechain.compliance.read-timeout", () -> "500ms");
    }

    @Autowired
    private MockMvc mvc;

    @Test
    void readTimeoutTriggersRetriesThenFallback() throws Exception {
        String location = mvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lotCode\":\"LOT-2029-000001\",\"productId\":1,\"quantity\":10,\"originCountry\":\"TN\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("Location");

        long start = System.nanoTime();
        mvc.perform(post(location + "/operations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"WEAVING\",\"site\":\"Monastir\",\"certificateId\":\"GOTS-2026-0001\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.certificateStatus").value("CERTIFICATE_UNVERIFIED"));
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

        assertThat(SOAP_REQUESTS.get()).isEqualTo(3);
        // 3 timeouts de 500 ms + backoff 200 ms puis 400 ms : bien en dessous des 3 x 1,5 s du serveur lent
        assertThat(elapsedMillis).isBetween(1_500L, 3_500L);
    }
}
