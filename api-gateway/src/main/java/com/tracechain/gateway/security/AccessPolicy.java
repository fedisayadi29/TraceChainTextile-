package com.tracechain.gateway.security;

import java.util.Set;
import org.springframework.http.HttpMethod;

/**
 * Règles de contrôle d'accès par méthode HTTP et chemin, en un seul endroit (testable sans
 * serveur). Tout ce qui n'est pas explicitement listé est refusé.
 */
public final class AccessPolicy {

    /** Niveau d'accès exigé par une requête. */
    public enum Access {
        /** Sans jeton. */
        PUBLIC(Set.of()),
        /** Lecture : MANUFACTURER ou AUDITOR. */
        READ(Set.of(Role.MANUFACTURER, Role.AUDITOR)),
        /** Écriture : MANUFACTURER uniquement. */
        WRITE(Set.of(Role.MANUFACTURER)),
        /** Route inconnue : refusée à tous. */
        DENY(Set.of());

        private final Set<Role> allowedRoles;

        Access(Set<Role> allowedRoles) {
            this.allowedRoles = allowedRoles;
        }

        public boolean allows(Role role) {
            return allowedRoles.contains(role);
        }
    }

    private static final String API = "/api/v1/";

    private AccessPolicy() {
    }

    public static Access requiredAccess(HttpMethod method, String path) {
        if (HttpMethod.OPTIONS.equals(method)) {
            // Requêtes préliminaires CORS : traitées par le filtre CORS, jamais authentifiées
            return Access.PUBLIC;
        }
        boolean read = HttpMethod.GET.equals(method) || HttpMethod.HEAD.equals(method);
        if (HttpMethod.POST.equals(method) && path.equals("/auth/token")) {
            return Access.PUBLIC;
        }
        if (read && (path.startsWith("/public/passport/") || path.startsWith(API + "public/"))) {
            return Access.PUBLIC;
        }
        // Documentation OpenAPI du passport-service (Swagger UI), en lecture seule et sans secret
        if (read && (path.equals("/swagger-ui.html") || path.startsWith("/swagger-ui/")
                || path.equals("/v3/api-docs") || path.startsWith("/v3/api-docs/"))) {
            return Access.PUBLIC;
        }
        if (read && (path.equals("/actuator/health") || path.startsWith("/actuator/health/")
                || path.equals("/actuator/info"))) {
            return Access.PUBLIC;
        }
        if (read && path.equals("/actuator/prometheus")) {
            return Access.READ;
        }
        if (path.startsWith(API)) {
            if (read) {
                // Inclut GET /lots/{id}/integrity : l'auditeur vérifie l'intégrité
                return Access.READ;
            }
            if (HttpMethod.POST.equals(method) || HttpMethod.PUT.equals(method)
                    || HttpMethod.PATCH.equals(method) || HttpMethod.DELETE.equals(method)) {
                return Access.WRITE;
            }
        }
        return Access.DENY;
    }
}
