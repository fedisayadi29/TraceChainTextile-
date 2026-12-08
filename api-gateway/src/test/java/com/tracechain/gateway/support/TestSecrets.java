package com.tracechain.gateway.support;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

/**
 * Secrets de test générés à l'exécution : aucun secret, mot de passe ni hachage n'est écrit
 * dans le code des tests.
 */
public final class TestSecrets {

    private static final SecureRandom RANDOM = new SecureRandom();

    private TestSecrets() {
    }

    /** Clé HS256 aléatoire de {@code bytes} octets, encodée en base64 (format de JWT_SECRET). */
    public static String randomBase64Key(int bytes) {
        byte[] key = new byte[bytes];
        RANDOM.nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }

    public static String randomPassword() {
        return "pwd-" + UUID.randomUUID();
    }
}
