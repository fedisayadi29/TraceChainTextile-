package com.tracechain.passport.web;

import static com.tracechain.passport.web.ProblemDocs.BAD_REQUEST;
import static com.tracechain.passport.web.ProblemDocs.CONFLICT;
import static com.tracechain.passport.web.ProblemDocs.NOT_FOUND;
import static com.tracechain.passport.web.ProblemDocs.PROBLEM_JSON;
import static com.tracechain.passport.web.ProblemDocs.SORT_PATTERN;

import com.tracechain.passport.dto.ProductPage;
import com.tracechain.passport.dto.ProductRequest;
import com.tracechain.passport.dto.ProductResponse;
import com.tracechain.passport.service.PageRequests;
import com.tracechain.passport.service.ProductService;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Référentiel des produits : CRUD + liste paginée. */
@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products", description = "Référentiel des produits textiles")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(operationId = "listProducts", summary = "Liste paginée des produits")
    @ApiResponse(responseCode = "200", description = "Page de produits")
    @ApiResponse(responseCode = "400", description = BAD_REQUEST,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ProductPage list(
            @Parameter(description = "Numéro de page, à partir de 0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Tri au format champ,asc|desc (champs : id, reference, name, createdAt)")
            @RequestParam(defaultValue = "id,asc") @Pattern(regexp = SORT_PATTERN) String sort) {
        return ProductPage.of(productService.list(PageRequests.of(page, size, sort, ProductService.SORTABLE_FIELDS)));
    }

    @PostMapping
    @Operation(operationId = "createProduct", summary = "Crée un produit (rôle MANUFACTURER)")
    @ApiResponse(responseCode = "201", description = "Produit créé",
            headers = @Header(name = "Location", description = "URI de la ressource créée"))
    @ApiResponse(responseCode = "400", description = BAD_REQUEST,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = CONFLICT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = productService.create(request);
        // URI relative : reste correcte derrière l'api-gateway, quel que soit l'hôte public
        return ResponseEntity.created(URI.create("/api/v1/products/" + created.id())).body(created);
    }

    @GetMapping("/{productId}")
    @Operation(operationId = "getProduct", summary = "Détail d'un produit")
    @ApiResponse(responseCode = "200", description = "Produit trouvé")
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ProductResponse get(@PathVariable @Min(1) Long productId) {
        return productService.get(productId);
    }

    @PutMapping("/{productId}")
    @Operation(operationId = "updateProduct", summary = "Remplace un produit (rôle MANUFACTURER)")
    @ApiResponse(responseCode = "200", description = "Produit mis à jour")
    @ApiResponse(responseCode = "400", description = BAD_REQUEST,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = CONFLICT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ProductResponse replace(@PathVariable @Min(1) Long productId, @Valid @RequestBody ProductRequest request) {
        return productService.replace(productId, request);
    }

    @DeleteMapping("/{productId}")
    @Operation(operationId = "deleteProduct", summary = "Supprime un produit sans lot rattaché (rôle MANUFACTURER)")
    @ApiResponse(responseCode = "204", description = "Produit supprimé")
    @ApiResponse(responseCode = "404", description = NOT_FOUND,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = CONFLICT,
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> delete(@PathVariable @Min(1) Long productId) {
        productService.delete(productId);
        return ResponseEntity.noContent().build();
    }
}
