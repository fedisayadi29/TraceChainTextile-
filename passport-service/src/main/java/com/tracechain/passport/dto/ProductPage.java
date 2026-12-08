package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

/** Page de produits : contenu + métadonnées (format stable, indépendant de Spring Data). */
public record ProductPage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ProductResponse> content,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PageMetadata page) {

    public static ProductPage of(Page<ProductResponse> page) {
        return new ProductPage(page.getContent(), PageMetadata.of(page));
    }
}
