package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Historique d'un lot, agrégé depuis le streaming gRPC GetHistory. */
public record TimelineResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long lotId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^LOT-[0-9]{4}-[0-9]{3,6}$") String lotCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<TimelineEvent> events) {
}
