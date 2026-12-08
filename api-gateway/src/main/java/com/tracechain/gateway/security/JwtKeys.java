package com.tracechain.gateway.security;

import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Construit la clé HS256 à partir du secret fourni en base64 (variable JWT_SECRET). */
public final class JwtKeys {

    /** HS256 exige une clé d'au moins 256 bits (RFC 7518, section 3.2). */
    static final int MIN_KEY_BYTES = 32;

    private JwtKeys() {
    }

    public static SecretKey hs256(String base64Secret) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(base64Secret.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("JWT_SECRET doit être encodé en base64 (ex. openssl rand -base64 48)", e);
        }
        if (key.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("JWT_SECRET trop court : " + key.length
                    + " octets après décodage, " + MIN_KEY_BYTES + " minimum pour HS256");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }
}
