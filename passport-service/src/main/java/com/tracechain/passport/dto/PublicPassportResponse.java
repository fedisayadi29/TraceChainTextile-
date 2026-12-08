package com.tracechain.passport.dto;

import com.tracechain.passport.model.CertificateStatus;
import com.tracechain.passport.model.ChainEventType;
import com.tracechain.passport.model.LotStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/** Passeport public (consommateur, marque) : aucune donnée interne (hachages, notes, identifiants techniques). */
public record PublicPassportResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^LOT-[0-9]{4}-[0-9]{3,6}$") String lotCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String productName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String composition,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String originCountry,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LotStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean recalled,
        String recallReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Étapes de fabrication publiées (sans données internes)")
        List<Step> steps) {

    /** Étape publiée : type, lieu, statut du certificat et date. */
    public record Step(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ChainEventType type,
            String site,
            CertificateStatus certificateStatus,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant timestamp) {
    }
}
