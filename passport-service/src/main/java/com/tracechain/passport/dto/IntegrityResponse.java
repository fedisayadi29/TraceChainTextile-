package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Résultat de la vérification de la chaîne (gRPC VerifyChain). */
public record IntegrityResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long lotId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean valid,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long checkedEvents,
        @Schema(description = "Séquence du premier maillon corrompu (null si la chaîne est valide)") Long firstCorruptedIndex,
        String reason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant verifiedAt) {
}
