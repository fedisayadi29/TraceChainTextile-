package com.tracechain.trace.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.trace.model.TraceEvent;
import com.tracechain.trace.model.TraceEventType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChainVerifierTest {

    private static final String LOT = "7";
    private static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");

    private final HashCalculator calculator = new HashCalculator();
    private final ChainVerifier verifier = new ChainVerifier(calculator);

    /** Construit une chaîne correcte de {@code size} maillons. */
    private List<TraceEvent> validChain(int size) {
        List<TraceEvent> events = new ArrayList<>();
        String previous = HashCalculator.GENESIS;
        TraceEventType[] types = TraceEventType.values();
        for (int i = 0; i < size; i++) {
            Instant at = T0.plusSeconds(60L * i);
            String payload = "{\"step\":" + i + "}";
            TraceEventType type = types[i % types.length];
            String hash = calculator.hash(previous, LOT, type, payload, at);
            events.add(new TraceEvent(LOT, i, type, payload, at, previous, hash));
            previous = hash;
        }
        return events;
    }

    private static TraceEvent copyWithPayload(TraceEvent e, String payload) {
        return new TraceEvent(e.getLotId(), e.getSequence(), e.getType(), payload, e.getRecordedAt(),
                e.getPreviousHash(), e.getHash());
    }

    @Test
    void validChainIsAccepted() {
        ChainVerification result = verifier.verify(validChain(4), 3L);

        assertThat(result.valid()).isTrue();
        assertThat(result.checkedEvents()).isEqualTo(4);
        assertThat(result.firstCorruptedIndex()).isEmpty();
    }

    @Test
    void emptyChainIsValid() {
        ChainVerification result = verifier.verify(List.of(), null);

        assertThat(result.valid()).isTrue();
        assertThat(result.checkedEvents()).isZero();
    }

    @Test
    void alteredPayloadIsDetectedAtTheAlteredLink() {
        List<TraceEvent> chain = validChain(4);
        chain.set(1, copyWithPayload(chain.get(1), "{\"step\":1,\"site\":\"Usine non declaree\"}"));

        ChainVerification result = verifier.verify(chain, 3L);

        assertThat(result.valid()).isFalse();
        assertThat(result.firstCorruptedIndex()).hasValue(1);
        assertThat(result.reason()).contains("altéré");
    }

    @Test
    void rewrittenHashIsDetectedOnTheNextLink() {
        // Le fraudeur modifie le maillon 1 ET recalcule son hachage : le maillon 2 ne pointe plus dessus
        List<TraceEvent> chain = validChain(4);
        TraceEvent original = chain.get(1);
        String forgedPayload = "{\"step\":1,\"forged\":true}";
        String forgedHash = calculator.hash(original.getPreviousHash(), LOT, original.getType(), forgedPayload,
                original.getRecordedAt());
        chain.set(1, new TraceEvent(LOT, 1, original.getType(), forgedPayload, original.getRecordedAt(),
                original.getPreviousHash(), forgedHash));

        ChainVerification result = verifier.verify(chain, 3L);

        assertThat(result.valid()).isFalse();
        assertThat(result.firstCorruptedIndex()).hasValue(2);
        assertThat(result.reason()).contains("previous_hash");
    }

    @Test
    void deletedMiddleLinkIsDetected() {
        List<TraceEvent> chain = validChain(4);
        chain.remove(2);

        ChainVerification result = verifier.verify(chain, 3L);

        assertThat(result.valid()).isFalse();
        assertThat(result.firstCorruptedIndex()).hasValue(2);
        assertThat(result.reason()).contains("séquence");
    }

    @Test
    void deletedLastLinkIsDetectedThanksToTheChainHead() {
        List<TraceEvent> chain = validChain(4);
        chain.removeLast();

        ChainVerification result = verifier.verify(chain, 3L);

        assertThat(result.valid()).isFalse();
        assertThat(result.firstCorruptedIndex()).hasValue(3);
        assertThat(result.reason()).contains("manquant");
    }

    @Test
    void firstLinkMustStartFromGenesis() {
        List<TraceEvent> chain = validChain(1);
        TraceEvent first = chain.getFirst();
        chain.set(0, new TraceEvent(LOT, 0, first.getType(), first.getPayload(), first.getRecordedAt(),
                "0".repeat(64), first.getHash()));

        ChainVerification result = verifier.verify(chain, 0L);

        assertThat(result.valid()).isFalse();
        assertThat(result.firstCorruptedIndex()).hasValue(0);
    }
}
