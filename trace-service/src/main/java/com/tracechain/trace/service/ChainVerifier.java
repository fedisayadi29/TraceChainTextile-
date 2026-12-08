package com.tracechain.trace.service;

import com.tracechain.trace.model.TraceEvent;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Recalcule toute la chaîne d'un lot et localise le premier maillon incohérent :
 * séquence discontinue (maillon supprimé ou inséré), previous_hash qui ne pointe pas sur le
 * maillon précédent, ou hachage recalculé différent du hachage stocké (contenu altéré).
 */
@Component
public class ChainVerifier {

    private final HashCalculator hashCalculator;

    public ChainVerifier(HashCalculator hashCalculator) {
        this.hashCalculator = hashCalculator;
    }

    /**
     * @param events             maillons du lot triés par séquence croissante
     * @param expectedLastSequence séquence du dernier maillon selon la tête de chaîne, ou
     *                           {@code null} si aucune tête n'est connue ; permet de détecter
     *                           la suppression des derniers maillons
     */
    public ChainVerification verify(List<TraceEvent> events, Long expectedLastSequence) {
        String expectedPrevious = HashCalculator.GENESIS;
        for (int index = 0; index < events.size(); index++) {
            TraceEvent event = events.get(index);
            long checked = index + 1L;
            if (event.getSequence() != index) {
                return ChainVerification.corrupted(checked, index,
                        "séquence discontinue : attendu " + index + ", trouvé " + event.getSequence());
            }
            if (!expectedPrevious.equals(event.getPreviousHash())) {
                return ChainVerification.corrupted(checked, index,
                        "previous_hash ne correspond pas au hachage du maillon précédent");
            }
            String recomputed = hashCalculator.hash(event.getPreviousHash(), event.getLotId(), event.getType(),
                    event.getPayload(), event.getRecordedAt());
            if (!recomputed.equals(event.getHash())) {
                return ChainVerification.corrupted(checked, index,
                        "hachage recalculé différent du hachage stocké : contenu du maillon altéré");
            }
            expectedPrevious = event.getHash();
        }
        if (expectedLastSequence != null && expectedLastSequence != events.size() - 1L) {
            return ChainVerification.corrupted(events.size(), events.size(),
                    "maillon(s) manquant(s) : la tête de chaîne annonce la séquence " + expectedLastSequence);
        }
        return ChainVerification.ok(events.size());
    }
}
