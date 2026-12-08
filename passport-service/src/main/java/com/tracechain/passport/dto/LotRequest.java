package com.tracechain.passport.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Corps de création d'un lot. Le produit référencé doit exister (sinon 422). */
public record LotRequest(
        @NotNull(message = "le code de lot est obligatoire")
        @Pattern(regexp = "^LOT-[0-9]{4}-[0-9]{3,6}$", message = "le code de lot doit suivre le format LOT-AAAA-NNN")
        @Schema(example = "LOT-2026-001")
        String lotCode,

        @NotNull(message = "le produit est obligatoire")
        @Min(value = 1, message = "l'identifiant de produit doit être positif")
        Long productId,

        @NotNull(message = "la quantité est obligatoire")
        @Min(value = 1, message = "la quantité doit être au moins 1")
        @Max(value = 1_000_000, message = "la quantité ne peut dépasser 1 000 000")
        Integer quantity,

        @NotNull(message = "le pays d'origine est obligatoire")
        @Pattern(regexp = "^[A-Z]{2}$", message = "le pays d'origine doit être un code ISO 3166-1 alpha-2 (ex. TN)")
        @Schema(description = "Code pays ISO 3166-1 alpha-2", example = "TN")
        String originCountry) {
}
