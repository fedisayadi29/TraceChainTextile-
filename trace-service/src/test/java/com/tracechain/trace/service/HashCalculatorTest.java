package com.tracechain.trace.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.trace.model.TraceEventType;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class HashCalculatorTest {

    private final HashCalculator calculator = new HashCalculator();
    private final Instant timestamp = Instant.parse("2026-12-01T10:15:30Z");

    @Test
    void matchesIndependentlyComputedReferenceVector() {
        // Valeur calculée hors Java (Python hashlib) sur
        // "GENESIS42EVENT_TYPE_WEAVING{\"site\":\"Monastir\"}2026-12-01T10:15:30.000Z"
        String hash = calculator.hash(HashCalculator.GENESIS, "42", TraceEventType.WEAVING,
                "{\"site\":\"Monastir\"}", timestamp);

        assertThat(hash).isEqualTo("90aea81d43840f01b88d127fddb7fceab7dd2abfd599952f086d85c2ab6d0cac");
    }

    @Test
    void timestampAlwaysHasThreeFractionDigits() {
        assertThat(HashCalculator.formatTimestamp(timestamp)).isEqualTo("2026-12-01T10:15:30.000Z");
        assertThat(HashCalculator.formatTimestamp(Instant.parse("2026-12-01T10:15:30.120Z")))
                .isEqualTo("2026-12-01T10:15:30.120Z");
    }

    @Test
    void anyChangedFieldChangesTheHash() {
        String reference = calculator.hash("GENESIS", "42", TraceEventType.WEAVING, "{}", timestamp);

        assertThat(calculator.hash("abc", "42", TraceEventType.WEAVING, "{}", timestamp)).isNotEqualTo(reference);
        assertThat(calculator.hash("GENESIS", "43", TraceEventType.WEAVING, "{}", timestamp)).isNotEqualTo(reference);
        assertThat(calculator.hash("GENESIS", "42", TraceEventType.DYEING, "{}", timestamp)).isNotEqualTo(reference);
        assertThat(calculator.hash("GENESIS", "42", TraceEventType.WEAVING, "{\"a\":1}", timestamp)).isNotEqualTo(reference);
        assertThat(calculator.hash("GENESIS", "42", TraceEventType.WEAVING, "{}", timestamp.plusMillis(1)))
                .isNotEqualTo(reference);
    }

    @Test
    void isDeterministicAndHexEncoded() {
        String first = calculator.hash("GENESIS", "42", TraceEventType.SEWING, "{}", timestamp);
        String second = calculator.hash("GENESIS", "42", TraceEventType.SEWING, "{}", timestamp);

        assertThat(first).isEqualTo(second).hasSize(64).matches("[0-9a-f]{64}");
    }
}
