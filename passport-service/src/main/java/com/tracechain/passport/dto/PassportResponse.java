package com.tracechain.passport.dto;

import com.tracechain.passport.model.LotStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Passeport numérique d'un lot (vue complète, authentifiée). */
public record PassportResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long lotId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^LOT-[0-9]{4}-[0-9]{3,6}$") String lotCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ProductResponse product,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int quantity,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String originCountry,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LotStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uri",
                description = "URL publique encodée dans le QR code") String qrPayload,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant generatedAt) {
}
