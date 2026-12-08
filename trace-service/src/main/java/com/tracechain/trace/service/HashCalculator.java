package com.tracechain.trace.service;

import com.tracechain.trace.model.TraceEventType;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Calcule le hachage d'un maillon :
 * {@code hex(SHA-256(previousHash + lotId + type + payload + timestamp))}.
 * Le format de l'horodatage est fixe (ISO-8601 UTC, toujours 3 décimales) pour que le même
 * maillon donne toujours la même chaîne de caractères, donc le même hachage.
 */
@Component
public class HashCalculator {

    /** previous_hash du premier maillon d'un lot. */
    public static final String GENESIS = "GENESIS";

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    public String hash(String previousHash, String lotId, TraceEventType type, String payload, Instant timestamp) {
        String material = previousHash + lotId + type.hashToken() + payload + formatTimestamp(timestamp);
        return HexFormat.of().formatHex(sha256().digest(material.getBytes(StandardCharsets.UTF_8)));
    }

    public static String formatTimestamp(Instant timestamp) {
        return TIMESTAMP_FORMAT.format(timestamp);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 fait partie des algorithmes obligatoires de toute JVM
            throw new IllegalStateException("SHA-256 indisponible dans cette JVM", e);
        }
    }
}
