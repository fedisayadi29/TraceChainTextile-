package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corps de création (POST) ou de remplacement (PUT) d'un produit. */
public record ProductRequest(
        // @NotNull et non @NotBlank : le motif refuse déjà toute valeur vide ou blanche
        @NotNull(message = "la référence est obligatoire")
        @Pattern(regexp = "^[A-Z0-9-]{3,30}$",
                message = "la référence doit contenir 3 à 30 caractères parmi A-Z, 0-9 et '-'")
        @Schema(example = "TSH-COT-001")
        String reference,

        @NotBlank(message = "le nom est obligatoire")
        @Size(min = 2, max = 120, message = "le nom doit contenir 2 à 120 caractères")
        @Schema(example = "T-shirt coton bio")
        String name,

        @NotBlank(message = "la composition est obligatoire")
        @Size(min = 2, max = 255, message = "la composition doit contenir 2 à 255 caractères")
        @Schema(example = "100% coton biologique")
        String composition) {
}
