package com.tracechain.passport.dto;

import com.tracechain.passport.model.ChainEventType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

/** Maillon de la chaîne exposé dans la timeline d'un lot. */
public record TimelineEvent(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uuid") String eventId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ChainEventType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Données métier enregistrées avec l'opération")
        Map<String, Object> payload,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant timestamp,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sequence,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String previousHash,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String hash) {
}
