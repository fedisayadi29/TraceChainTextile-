package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Représentation publique d'un produit (jamais l'entité JPA). */
public record ProductResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reference,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String composition,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {
}
