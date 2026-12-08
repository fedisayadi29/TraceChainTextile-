package com.tracechain.passport.web;

/** Constantes partagées par les annotations OpenAPI des contrôleurs. */
final class ProblemDocs {

    static final String PROBLEM_JSON = "application/problem+json";
    static final String BAD_REQUEST = "Requête invalide (validation Jakarta, paramètre mal formé)";
    static final String NOT_FOUND = "Ressource introuvable";
    static final String CONFLICT = "Conflit d'état (doublon de référence ou de lotCode, ressource encore utilisée)";
    static final String UNPROCESSABLE = "Requête bien formée mais refusée par une règle métier";
    static final String SORT_PATTERN = "^[a-zA-Z]+(,(asc|desc))?$";
    static final String CERTIFICATE_REJECTED = "Certificat expiré, inconnu ou révoqué selon le compliance-service (faute SOAP)";
    static final String CHAIN_CONFLICT = "Lot rappelé, ou chaîne de traçabilité déjà corrompue (gRPC FAILED_PRECONDITION)";
    static final String BAD_GATEWAY = "Erreur inattendue du trace-service (autre statut gRPC)";
    static final String UNAVAILABLE = "trace-service indisponible (gRPC UNAVAILABLE)";
    static final String TIMEOUT = "Deadline de 2 s dépassée vers le trace-service (gRPC DEADLINE_EXCEEDED)";

    private ProblemDocs() {
    }
}
