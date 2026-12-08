package com.tracechain.passport.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tracechain.passport.support.EmbeddedPostgresSupport;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Intégration REST /api/v1/products : vraie base PostgreSQL, Flyway, seed de démonstration. */
@SpringBootTest
@AutoConfigureMockMvc
class ProductApiIntegrationTest extends EmbeddedPostgresSupport {

    private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

    @Autowired
    private MockMvc mvc;

    /** Référence unique par test : les tests partagent la même base. */
    private static String uniqueReference() {
        return "TST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private static String productJson(String reference) {
        return """
                {"reference":"%s","name":"T-shirt test","composition":"100%% coton"}""".formatted(reference);
    }

    private long createProduct(String reference) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(reference)))
                .andExpect(status().isCreated())
                .andReturn();
        String location = result.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void createReturns201WithLocationAndBody() throws Exception {
        String reference = uniqueReference();

        mvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(productJson(reference)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/v1/products/\\d+")))
                .andExpect(jsonPath("$.reference").value(reference))
                .andExpect(jsonPath("$.createdAt").isString());
    }

    @Test
    void listIsPaginatedAndContainsSeedProducts() throws Exception {
        mvc.perform(get("/api/v1/products").param("page", "0").param("size", "2").param("sort", "reference,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalElements").value(greaterThanOrEqualTo(3)));

        mvc.perform(get("/api/v1/products").param("size", "100"))
                .andExpect(jsonPath("$.content[*].reference", hasItem("TSH-COT-001")));
    }

    @Test
    void getUpdateAndDeleteLifecycle() throws Exception {
        long id = createProduct(uniqueReference());
        String newReference = uniqueReference();

        mvc.perform(put("/api/v1/products/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(productJson(newReference)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value(newReference));
        mvc.perform(get("/api/v1/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value(newReference));
        mvc.perform(delete("/api/v1/products/{id}", id))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/products/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownProductIs404ProblemDetail() throws Exception {
        mvc.perform(get("/api/v1/products/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Ressource introuvable"))
                .andExpect(jsonPath("$.detail").value("produit 999999 introuvable"))
                .andExpect(jsonPath("$.instance").value("/api/v1/products/999999"));
    }

    @Test
    void invalidBodyIs400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reference\":\"bad ref\",\"name\":\"\",\"composition\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Requête invalide"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("reference")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("name")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("composition")));
    }

    @Test
    void malformedJsonIs400() throws Exception {
        mvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content("{\"reference\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON));
    }

    @Test
    void invalidPagingParametersAre400() throws Exception {
        mvc.perform(get("/api/v1/products").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));
        mvc.perform(get("/api/v1/products").param("sort", "password,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("password")));
    }

    @Test
    void duplicateReferenceIs409() throws Exception {
        mvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(productJson("TSH-COT-001")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", containsString("TSH-COT-001")));
    }

    @Test
    void deletingAProductThatHasLotsIs409() throws Exception {
        // Produit du seed TSH-COT-001 : il possède les lots LOT-2026-001 et LOT-2026-002
        mvc.perform(get("/api/v1/products").param("size", "100").param("sort", "id,asc"))
                .andExpect(jsonPath("$.content[0].reference").value("TSH-COT-001"));
        mvc.perform(delete("/api/v1/products/{id}", 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("possède des lots")));
    }
}
