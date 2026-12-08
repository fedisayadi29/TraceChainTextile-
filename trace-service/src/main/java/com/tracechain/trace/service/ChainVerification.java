package com.tracechain.trace.service;

import java.util.OptionalLong;

/**
 * Résultat de la vérification d'une chaîne.
 *
 * @param valid               vrai si tous les maillons sont cohérents
 * @param checkedEvents       nombre de maillons examinés
 * @param firstCorruptedIndex séquence du premier maillon incohérent (absent si valide)
 * @param reason              explication lisible (absente si valide)
 */
public record ChainVerification(boolean valid, long checkedEvents, OptionalLong firstCorruptedIndex, String reason) {

    public static ChainVerification ok(long checkedEvents) {
        return new ChainVerification(true, checkedEvents, OptionalLong.empty(), null);
    }

    public static ChainVerification corrupted(long checkedEvents, long index, String reason) {
        return new ChainVerification(false, checkedEvents, OptionalLong.of(index), reason);
    }
}
