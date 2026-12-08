package com.tracechain.passport.web;

import static com.tracechain.passport.web.ProblemDocs.BAD_GATEWAY;
import static com.tracechain.passport.web.ProblemDocs.NOT_FOUND;
import static com.tracechain.passport.web.ProblemDocs.PROBLEM_JSON;
import static com.tracechain.passport.web.ProblemDocs.TIMEOUT;
import static com.tracechain.passport.web.ProblemDocs.UNAVAILABLE;

import com.tracechain.passport.dto.PassportResponse;
import com.tracechain.passport.dto.PublicPassportResponse;
import com.tracechain.passport.service.PassportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Passeport numérique : vue complète, QR code et vue publique (cible du QR code). */
@RestController
@Tag(name = "Passport", description = "Passeport numérique et QR code")
public class PassportController {

    private final PassportService passportService;

    public PassportController(PassportService passportService) {
        this.passportService = passportService;
    }

    @GetMapping("/api/v1/lots/{lotId}/passport")
    @Operation(operationId = "getPassport", summary = "Passeport numérique du lot (généré au premier appel)")
    @ApiResponse(responseCode = "200", description = "Passeport du lot")
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PassportResponse passport(@PathVariable @Min(1) Long lotId) {
        return passportService.passport(lotId);
    }

    @GetMapping(value = "/api/v1/lots/{lotId}/passport/qr", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(operationId = "getPassportQrCode", summary = "QR code PNG pointant vers la page publique du passeport")
    @ApiResponse(responseCode = "200", description = "Image PNG du QR code",
            content = @Content(mediaType = MediaType.IMAGE_PNG_VALUE, schema = @Schema(type = "string", format = "binary")))
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public byte[] qrCode(@PathVariable @Min(1) Long lotId) {
        return passportService.qrCode(lotId);
    }

    @GetMapping("/api/v1/public/passport/{lotCode}")
    @Tag(name = "Public", description = "Consultation publique du passeport (sans authentification)")
    @SecurityRequirements
    @Operation(operationId = "getPublicPassport", summary = "Passeport public d'un lot (lecture seule, sans JWT)",
            description = "Route ouverte sur la gateway (également exposée sous /public/passport/{lotCode}). "
                    + "Ne divulgue que les informations destinées au consommateur et à la marque.")
    @ApiResponse(responseCode = "200", description = "Passeport public")
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "502", description = BAD_GATEWAY,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = UNAVAILABLE,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "504", description = TIMEOUT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PublicPassportResponse publicPassport(
            @PathVariable @Pattern(regexp = "^LOT-[0-9]{4}-[0-9]{3,6}$") String lotCode) {
        return passportService.publicPassport(lotCode);
    }
}
