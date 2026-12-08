package com.tracechain.passport.web;

import static com.tracechain.passport.web.ProblemDocs.BAD_GATEWAY;
import static com.tracechain.passport.web.ProblemDocs.BAD_REQUEST;
import static com.tracechain.passport.web.ProblemDocs.CERTIFICATE_REJECTED;
import static com.tracechain.passport.web.ProblemDocs.CHAIN_CONFLICT;
import static com.tracechain.passport.web.ProblemDocs.NOT_FOUND;
import static com.tracechain.passport.web.ProblemDocs.PROBLEM_JSON;
import static com.tracechain.passport.web.ProblemDocs.TIMEOUT;
import static com.tracechain.passport.web.ProblemDocs.UNAVAILABLE;

import com.tracechain.passport.dto.IntegrityResponse;
import com.tracechain.passport.dto.OperationRequest;
import com.tracechain.passport.dto.OperationResponse;
import com.tracechain.passport.dto.TimelineResponse;
import com.tracechain.passport.service.OperationService;
import com.tracechain.passport.service.TraceabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.net.URI;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Traçabilité d'un lot : opérations (SOAP puis gRPC), timeline (streaming) et intégrité. */
@RestController
@RequestMapping("/api/v1/lots/{lotId}")
@Tag(name = "Traceability", description = "Opérations, timeline et intégrité (délégué au trace-service en gRPC)")
public class TraceabilityController {

    private final OperationService operationService;
    private final TraceabilityService traceabilityService;

    public TraceabilityController(OperationService operationService, TraceabilityService traceabilityService) {
        this.operationService = operationService;
        this.traceabilityService = traceabilityService;
    }

    @PostMapping("/operations")
    @Operation(operationId = "recordOperation", summary = "Enregistre une opération de fabrication (rôle MANUFACTURER)",
            description = "Si certificateId est fourni, le certificat est vérifié auprès du compliance-service (SOAP, "
                    + "timeouts 2 s / 3 s, retry avec backoff exponentiel et circuit breaker). Indisponible : "
                    + "l'opération est enregistrée avec certificateStatus = CERTIFICATE_UNVERIFIED (repli). "
                    + "L'opération est ensuite ajoutée à la chaîne (gRPC RecordEvent, deadline 2 s).")
    @ApiResponse(responseCode = "201", description = "Opération enregistrée dans la chaîne",
            headers = @Header(name = "Location", description = "URI de la ressource créée"))
    @ApiResponse(responseCode = "400", description = BAD_REQUEST,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = CHAIN_CONFLICT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = CERTIFICATE_REJECTED,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "502", description = BAD_GATEWAY,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = UNAVAILABLE,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "504", description = TIMEOUT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<OperationResponse> recordOperation(@PathVariable @Min(1) Long lotId,
                                                             @Valid @RequestBody OperationRequest request) {
        OperationResponse recorded = operationService.record(lotId, request);
        // L'opération vit dans la chaîne du trace-service : la ressource qui la contient est la timeline
        return ResponseEntity.created(URI.create("/api/v1/lots/" + lotId + "/timeline")).body(recorded);
    }

    @GetMapping("/timeline")
    @Operation(operationId = "getTimeline", summary = "Historique du lot (gRPC GetHistory en streaming, agrégé)")
    @ApiResponse(responseCode = "200", description = "Événements dans l'ordre de la chaîne (liste vide si aucune opération)")
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "502", description = BAD_GATEWAY,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = UNAVAILABLE,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "504", description = TIMEOUT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public TimelineResponse timeline(@PathVariable @Min(1) Long lotId) {
        return traceabilityService.timeline(lotId);
    }

    @GetMapping("/integrity")
    @Operation(operationId = "verifyIntegrity", summary = "Vérifie l'intégrité de la chaîne (gRPC VerifyChain)")
    @ApiResponse(responseCode = "200", description = "Résultat de la vérification")
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "502", description = BAD_GATEWAY,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = UNAVAILABLE,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "504", description = TIMEOUT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public IntegrityResponse integrity(@PathVariable @Min(1) Long lotId) {
        return traceabilityService.integrity(lotId);
    }
}
