package com.tracechain.passport.dto;

import com.tracechain.passport.model.CertificateStatus;
import com.tracechain.passport.model.OperationType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** Opération enregistrée dans la chaîne du trace-service. */
public record OperationResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uuid") String eventId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Long lotId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OperationType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String site,
        String certificateId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) CertificateStatus certificateStatus,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant timestamp,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long sequence,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[0-9a-f]{64}$") String hash) {
}
