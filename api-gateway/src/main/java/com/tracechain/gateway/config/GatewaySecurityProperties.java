package com.tracechain.gateway.config;

import com.tracechain.gateway.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Paramètres de sécurité, tous alimentés par variables d'environnement : aucune valeur
 * sensible n'est écrite dans le code. Validés au démarrage : une variable manquante empêche
 * la gateway de démarrer, avec un message explicite.
 */
@Validated
@ConfigurationProperties(prefix = "tracechain.security")
public record GatewaySecurityProperties(@Valid @NotNull Jwt jwt,
                                        @NotEmpty List<@Valid DemoUser> users,
                                        @Valid @NotNull Cors cors) {

    /**
     * @param secret    clé HS256 en base64 (JWT_SECRET)
     * @param ttl       durée de validité d'un jeton émis
     * @param issuer    valeur de la revendication « iss », vérifiée à la validation
     * @param clockSkew tolérance d'horloge sur exp / nbf
     */
    public record Jwt(@NotBlank String secret, @NotNull Duration ttl, @NotBlank String issuer,
                      @NotNull Duration clockSkew) {
    }

    /** Compte de démonstration : seul le hachage bcrypt du mot de passe est connu. */
    public record DemoUser(@NotBlank String username, @NotBlank String passwordHash, @NotNull Role role) {
    }

    /** Origines autorisées à appeler la gateway depuis un navigateur (CORS_ALLOWED_ORIGINS, séparées par des virgules). */
    public record Cors(@NotEmpty List<String> allowedOrigins) {
    }
}
