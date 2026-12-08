package com.tracechain.passport.dto;

import com.tracechain.passport.model.OperationType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Déclaration d'une opération de fabrication sur un lot. */
public record OperationRequest(
        @NotNull(message = "le type d'opération est obligatoire")
        OperationType type,

        @NotBlank(message = "le site est obligatoire")
        @Size(min = 2, max = 120, message = "le site doit contenir 2 à 120 caractères")
        @Schema(description = "Atelier ou usine où l'opération a eu lieu", example = "Atelier de tissage - Monastir")
        String site,

        @Pattern(regexp = "^[A-Z0-9]+(-[A-Z0-9]+)*$", message = "identifiant de certificat invalide (ex. GOTS-2026-0001)")
        @Size(min = 3, max = 40, message = "l'identifiant de certificat doit contenir 3 à 40 caractères")
        @Schema(example = "GOTS-2026-0001")
        String certificateId,

        @Size(max = 500, message = "les notes ne peuvent dépasser 500 caractères")
        String notes) {
}
