package com.tracechain.passport.client.trace;

/**
 * Résultat de VerifyChain.
 *
 * @param firstCorruptedIndex séquence du premier maillon corrompu, {@code null} si la chaîne est valide
 * @param reason              explication, {@code null} si la chaîne est valide
 */
public record ChainCheck(boolean valid, long checkedEvents, Long firstCorruptedIndex, String reason) {

    /** Lot sans aucun événement : chaîne vide, donc intègre. */
    public static ChainCheck empty() {
        return new ChainCheck(true, 0, null, null);
    }
}
