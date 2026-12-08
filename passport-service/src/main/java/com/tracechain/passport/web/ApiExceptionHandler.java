package com.tracechain.passport.web;

import com.tracechain.passport.client.compliance.CertificateRejectedException;
import com.tracechain.passport.client.trace.TraceCallException;
import com.tracechain.passport.exception.BusinessRuleException;
import com.tracechain.passport.exception.ConflictException;
import com.tracechain.passport.exception.InvalidSortException;
import com.tracechain.passport.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Gestion centralisée des erreurs : toutes les réponses d'erreur sont des ProblemDetail
 * (RFC 9457, application/problem+json). Les erreurs du framework (JSON illisible, méthode non
 * supportée, route inconnue...) sont traitées par la classe mère ; on complète la validation
 * avec la liste des champs en erreur et on traduit les exceptions métier.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Corps JSON invalide (@Valid) : 400 avec le détail de chaque champ. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> fieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    /** Paramètres de requête ou de chemin invalides (contraintes sur les méthodes) : 400. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
                                                                            HttpHeaders headers, HttpStatusCode status,
                                                                            WebRequest request) {
        List<Map<String, String>> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> fieldError(fieldName(result.getMethodParameter().getParameterName(), error),
                                error.getDefaultMessage())))
                .toList();
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    @ExceptionHandler(InvalidSortException.class)
    public ProblemDetail invalidSort(InvalidSortException ex, HttpServletRequest request) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Requête invalide", ex.getMessage(), request);
        problem.setProperty("errors", List.of(fieldError("sort", ex.getMessage())));
        return problem;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail notFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "Ressource introuvable", ex.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail conflict(ConflictException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "Conflit", ex.getMessage(), request);
    }

    /**
     * Filet de sécurité : deux requêtes simultanées peuvent passer le contrôle applicatif de
     * doublon ; la contrainte d'unicité de la base tranche, et on répond 409 plutôt que 500.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail integrityViolation(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Contrainte d'intégrité violée sur {} : {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return problem(HttpStatus.CONFLICT, "Conflit",
                "la requête viole une contrainte d'unicité ou de référence", request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail businessRule(BusinessRuleException ex, HttpServletRequest request) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "Règle métier non respectée", ex.getMessage(), request);
    }

    /** Faute SOAP métier (certificat expiré, inconnu) ou certificat révoqué : 422 avec le code du refus. */
    @ExceptionHandler(CertificateRejectedException.class)
    public ProblemDetail certificateRejected(CertificateRejectedException ex, HttpServletRequest request) {
        ProblemDetail problem = problem(HttpStatus.UNPROCESSABLE_CONTENT, "Certificat refusé", ex.getMessage(), request);
        problem.setProperty("certificateId", ex.certificateId());
        problem.setProperty("reason", ex.reason());
        return problem;
    }

    /**
     * Statut gRPC du trace-service -> code HTTP : NOT_FOUND 404, INVALID_ARGUMENT 400,
     * DEADLINE_EXCEEDED 504, UNAVAILABLE 503, FAILED_PRECONDITION (chaîne corrompue) 409,
     * tout autre statut 502 (erreur de l'amont, pas du passport-service).
     */
    @ExceptionHandler(TraceCallException.class)
    public ProblemDetail traceCall(TraceCallException ex, HttpServletRequest request) {
        HttpStatus status = switch (ex.code()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_ARGUMENT -> HttpStatus.BAD_REQUEST;
            case DEADLINE_EXCEEDED -> HttpStatus.GATEWAY_TIMEOUT;
            case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case FAILED_PRECONDITION -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_GATEWAY;
        };
        log.warn("Appel gRPC vers le trace-service en échec ({} -> HTTP {}) : {}", ex.code(), status.value(), ex.getMessage());
        ProblemDetail problem = problem(status, "Service de traçabilité : " + ex.code(), ex.getMessage(), request);
        problem.setProperty("grpcStatus", ex.code().name());
        return problem;
    }

    private static ProblemDetail validationProblem(List<Map<String, String>> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "la requête contient " + errors.size() + " erreur(s) de validation");
        problem.setTitle("Requête invalide");
        problem.setProperty("errors", errors);
        return problem;
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }

    private static String fieldName(String parameterName, MessageSourceResolvable error) {
        return error instanceof FieldError fieldError ? fieldError.getField() : parameterName;
    }

    private static Map<String, String> fieldError(String field, String message) {
        return Map.of("field", field, "message", message == null ? "valeur invalide" : message);
    }
}
