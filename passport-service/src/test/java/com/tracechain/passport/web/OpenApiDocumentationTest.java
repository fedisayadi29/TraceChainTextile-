package com.tracechain.passport.web;

import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tracechain.passport.support.EmbeddedPostgresSupport;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * La spécification générée par springdoc expose les opérations implémentées sous les
 * operationId du contrat, et est exportée dans target/openapi/ pour comparaison avec
 * contracts/openapi/passport-v1.yaml.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocumentationTest extends EmbeddedPostgresSupport {

    @Autowired
    private MockMvc mvc;

    @Test
    void generatedSpecificationMatchesContractOperationIds() throws Exception {
        String json = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/products'].get.operationId").value("listProducts"))
                .andExpect(jsonPath("$.paths['/api/v1/products'].post.operationId").value("createProduct"))
                .andExpect(jsonPath("$.paths['/api/v1/products/{productId}'].get.operationId").value("getProduct"))
                .andExpect(jsonPath("$.paths['/api/v1/products/{productId}'].put.operationId").value("updateProduct"))
                .andExpect(jsonPath("$.paths['/api/v1/products/{productId}'].delete.operationId").value("deleteProduct"))
                .andExpect(jsonPath("$.paths['/api/v1/lots'].get.operationId").value("listLots"))
                .andExpect(jsonPath("$.paths['/api/v1/lots'].post.operationId").value("createLot"))
                .andExpect(jsonPath("$.paths['/api/v1/lots/{lotId}'].get.operationId").value("getLot"))
                .andExpect(jsonPath("$.paths['/api/v1/lots/{lotId}/operations'].post.operationId").value("recordOperation"))
                .andExpect(jsonPath("$.paths['/api/v1/lots/{lotId}/timeline'].get.operationId").value("getTimeline"))
                .andExpect(jsonPath("$.paths['/api/v1/lots/{lotId}/integrity'].get.operationId").value("verifyIntegrity"))
                .andExpect(jsonPath("$.paths['/api/v1/lots/{lotId}/passport'].get.operationId").value("getPassport"))
                .andExpect(jsonPath("$.paths['/api/v1/lots/{lotId}/passport/qr'].get.operationId").value("getPassportQrCode"))
                .andExpect(jsonPath("$.paths['/api/v1/lots/{lotId}/recall'].post.operationId").value("recallLot"))
                .andExpect(jsonPath("$.paths['/api/v1/public/passport/{lotCode}'].get.operationId").value("getPublicPassport"))
                .andExpect(jsonPath("$.paths['/api/v1/public/passport/{lotCode}'].get.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/lots'].post.responses", hasKey("422")))
                .andExpect(jsonPath("$.components.securitySchemes", hasKey("bearerAuth")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        Path output = Path.of("target", "openapi", "passport-v1.generated.json");
        Files.createDirectories(output.getParent());
        Files.writeString(output, json, StandardCharsets.UTF_8);
    }

    @Test
    void swaggerUiIsServed() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
