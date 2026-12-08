package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

/** Page de lots : contenu + métadonnées (format stable, indépendant de Spring Data). */
public record LotPage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LotResponse> content,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PageMetadata page) {

    public static LotPage of(Page<LotResponse> page) {
        return new LotPage(page.getContent(), PageMetadata.of(page));
    }
}
