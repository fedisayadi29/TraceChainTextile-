package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Demande de rappel d'un lot. */
public record RecallRequest(
        @NotBlank(message = "le motif du rappel est obligatoire")
        @Size(min = 5, max = 500, message = "le motif doit contenir 5 à 500 caractères")
        @Schema(example = "Défaut de teinture détecté par la marque")
        String reason) {
}
