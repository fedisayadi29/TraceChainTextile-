package com.tracechain.passport.web;

import static com.tracechain.passport.web.ProblemDocs.BAD_GATEWAY;
import static com.tracechain.passport.web.ProblemDocs.BAD_REQUEST;
import static com.tracechain.passport.web.ProblemDocs.TIMEOUT;
import static com.tracechain.passport.web.ProblemDocs.UNAVAILABLE;
import static com.tracechain.passport.web.ProblemDocs.CONFLICT;
import static com.tracechain.passport.web.ProblemDocs.NOT_FOUND;
import static com.tracechain.passport.web.ProblemDocs.PROBLEM_JSON;
import static com.tracechain.passport.web.ProblemDocs.SORT_PATTERN;
import static com.tracechain.passport.web.ProblemDocs.UNPROCESSABLE;

import com.tracechain.passport.dto.LotPage;
import com.tracechain.passport.dto.LotRequest;
import com.tracechain.passport.dto.LotResponse;
import com.tracechain.passport.dto.RecallRequest;
import com.tracechain.passport.dto.RecallResponse;
import com.tracechain.passport.model.LotStatus;
import com.tracechain.passport.service.LotService;
import com.tracechain.passport.service.RecallService;
import com.tracechain.passport.service.PageRequests;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lots de production : création, lecture et rappel. */
@RestController
@RequestMapping("/api/v1/lots")
@Tag(name = "Lots", description = "Lots de production et leur cycle de vie")
public class LotController {

    private final LotService lotService;
    private final RecallService recallService;

    public LotController(LotService lotService, RecallService recallService) {
        this.lotService = lotService;
        this.recallService = recallService;
    }

    @GetMapping
    @Operation(operationId = "listLots", summary = "Liste paginée des lots")
    @ApiResponse(responseCode = "200", description = "Page de lots")
    @ApiResponse(responseCode = "400", description = BAD_REQUEST,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public LotPage list(
            @Parameter(description = "Numéro de page, à partir de 0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Tri au format champ,asc|desc (champs : id, lotCode, quantity, status, createdAt)")
            @RequestParam(defaultValue = "id,asc") @Pattern(regexp = SORT_PATTERN) String sort,
            @RequestParam(required = false) LotStatus status) {
        return LotPage.of(lotService.list(status, PageRequests.of(page, size, sort, LotService.SORTABLE_FIELDS)));
    }

    @PostMapping
    @Operation(operationId = "createLot", summary = "Crée un lot pour un produit existant (rôle MANUFACTURER)")
    @ApiResponse(responseCode = "201", description = "Lot créé (statut IN_PRODUCTION)",
            headers = @Header(name = "Location", description = "URI de la ressource créée"))
    @ApiResponse(responseCode = "400", description = BAD_REQUEST,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = CONFLICT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = UNPROCESSABLE,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<LotResponse> create(@Valid @RequestBody LotRequest request) {
        LotResponse created = lotService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/lots/" + created.id())).body(created);
    }

    @PostMapping("/{lotId}/recall")
    @Operation(operationId = "recallLot", summary = "Rappelle un lot (rôle MANUFACTURER)",
            description = "Ajoute un événement EVENT_TYPE_RECALL à la chaîne de traçabilité, puis crée un Recall "
                    + "et passe le lot au statut RECALLED.")
    @ApiResponse(responseCode = "201", description = "Rappel enregistré",
            headers = @Header(name = "Location", description = "URI de la ressource créée"))
    @ApiResponse(responseCode = "400", description = BAD_REQUEST,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Lot déjà rappelé, ou chaîne de traçabilité corrompue",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "502", description = BAD_GATEWAY,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = UNAVAILABLE,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "504", description = TIMEOUT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<RecallResponse> recall(@PathVariable @Min(1) Long lotId,
                                                 @Valid @RequestBody RecallRequest request) {
        RecallResponse recall = recallService.recall(lotId, request);
        // Le rappel modifie le lot (statut RECALLED) : Location désigne le lot
        return ResponseEntity.created(URI.create("/api/v1/lots/" + lotId)).body(recall);
    }

    @GetMapping("/{lotId}")
    @Operation(operationId = "getLot", summary = "Détail d'un lot")
    @ApiResponse(responseCode = "200", description = "Lot trouvé")
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public LotResponse get(@PathVariable @Min(1) Long lotId) {
        return lotService.get(lotId);
    }
}
