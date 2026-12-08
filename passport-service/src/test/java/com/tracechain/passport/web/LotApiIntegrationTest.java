package com.tracechain.passport.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tracechain.passport.support.EmbeddedPostgresSupport;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Intégration REST /api/v1/lots : création, lecture, liste filtrée, erreurs 400/404/409/422. */
@SpringBootTest
@AutoConfigureMockMvc
class LotApiIntegrationTest extends EmbeddedPostgresSupport {

    @Autowired
    private MockMvc mvc;

    /** Code de lot unique par test (les codes du seed vont de 001 à 004). */
    private static String uniqueLotCode() {
        return "LOT-2027-" + ThreadLocalRandom.current().nextInt(100_000, 999_999);
    }

    private static String lotJson(String lotCode, long productId) {
        return """
                {"lotCode":"%s","productId":%d,"quantity":420,"originCountry":"TN"}""".formatted(lotCode, productId);
    }

    @Test
    void createReturns201InProduction() throws Exception {
        String lotCode = uniqueLotCode();

        mvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON).content(lotJson(lotCode, 2)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/v1/lots/\\d+")))
                .andExpect(jsonPath("$.lotCode").value(lotCode))
                .andExpect(jsonPath("$.productId").value(2))
                .andExpect(jsonPath("$.status").value("IN_PRODUCTION"));
    }

    @Test
    void seedLotIsReadable() throws Exception {
        mvc.perform(get("/api/v1/lots/{id}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lotCode").value("LOT-2026-001"))
                .andExpect(jsonPath("$.status").value("SHIPPED"));
    }

    @Test
    void listCanBeFilteredByStatus() throws Exception {
        mvc.perform(get("/api/v1/lots").param("status", "SHIPPED").param("sort", "lotCode,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].status", everyItem(is("SHIPPED"))))
                .andExpect(jsonPath("$.content[*].lotCode", hasItem("LOT-2026-001")));
    }

    @Test
    void unknownLotIs404() throws Exception {
        mvc.perform(get("/api/v1/lots/{id}", 888_888))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("lot 888888 introuvable"));
    }

    @Test
    void invalidLotIs400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lotCode\":\"L1\",\"productId\":1,\"quantity\":0,\"originCountry\":\"tunisie\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("lotCode")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("quantity")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("originCountry")));
    }

    @Test
    void invalidStatusFilterIs400() throws Exception {
        mvc.perform(get("/api/v1/lots").param("status", "LOST"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void duplicateLotCodeIs409() throws Exception {
        mvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON).content(lotJson("LOT-2026-001", 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflit"))
                .andExpect(jsonPath("$.detail", containsString("LOT-2026-001")));
    }

    @Test
    void lotForUnknownProductIs422() throws Exception {
        mvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON).content(lotJson(uniqueLotCode(), 777_777)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Règle métier non respectée"))
                .andExpect(jsonPath("$.detail", containsString("777777")));
    }
}
