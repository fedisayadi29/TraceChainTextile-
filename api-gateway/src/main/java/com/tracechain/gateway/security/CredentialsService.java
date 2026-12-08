package com.tracechain.gateway.security;

import com.tracechain.gateway.config.GatewaySecurityProperties;
import com.tracechain.gateway.config.GatewaySecurityProperties.DemoUser;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Vérifie un couple identifiant / mot de passe contre les comptes de démonstration (hachages
 * bcrypt fournis par variables d'environnement). Aucun mot de passe en clair n'est stocké.
 */
@Service
public class CredentialsService {

    private final Map<String, DemoUser> usersByName;
    private final PasswordEncoder passwordEncoder;
    /** Hachage bcrypt d'une valeur aléatoire, calculé au démarrage pour les identifiants inconnus. */
    private final String unknownUserHash;

    public CredentialsService(GatewaySecurityProperties properties, PasswordEncoder passwordEncoder) {
        this.usersByName = properties.users().stream()
                .collect(Collectors.toUnmodifiableMap(DemoUser::username, Function.identity()));
        this.passwordEncoder = passwordEncoder;
        this.unknownUserHash = passwordEncoder.encode(java.util.UUID.randomUUID().toString());
    }

    /** @return le rôle de l'utilisateur si les identifiants sont corrects */
    public Optional<Role> authenticate(String username, String password) {
        DemoUser user = usersByName.get(username);
        // Comparaison bcrypt même pour un identifiant inconnu : temps de réponse identique,
        // on ne révèle pas quels identifiants existent
        boolean matches = passwordEncoder.matches(password, user == null ? unknownUserHash : user.passwordHash());
        return user != null && matches ? Optional.of(user.role()) : Optional.empty();
    }
}
