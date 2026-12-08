package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Rappel enregistré. */
public record RecallResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long lotId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {
}
