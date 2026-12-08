package com.tracechain.passport.dto;

import com.tracechain.passport.model.LotStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Représentation publique d'un lot (jamais l'entité JPA). */
public record LotResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^LOT-[0-9]{4}-[0-9]{3,6}$") String lotCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long productId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int quantity,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String originCountry,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LotStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {
}
