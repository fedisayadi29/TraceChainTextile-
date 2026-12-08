package com.tracechain.trace.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tracechain.trace.config.TraceProperties;
import com.tracechain.trace.exception.InvalidTraceRequestException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PayloadNormalizerTest {

    private final PayloadNormalizer normalizer =
            new PayloadNormalizer(JsonMapper.builder().build(), new TraceProperties(64));

    @Test
    void rewritesJsonInCompactForm() {
        assertThat(normalizer.normalize("{ \"site\" : \"Monastir\",\n \"qty\": 10 }"))
                .isEqualTo("{\"site\":\"Monastir\",\"qty\":10}");
    }

    @Test
    void rejectsMissingOrInvalidJson() {
        assertThatThrownBy(() -> normalizer.normalize(" ")).isInstanceOf(InvalidTraceRequestException.class);
        assertThatThrownBy(() -> normalizer.normalize("{site:"))
                .isInstanceOf(InvalidTraceRequestException.class).hasMessageContaining("JSON valide");
    }

    @Test
    void rejectsNonObjectJson() {
        assertThatThrownBy(() -> normalizer.normalize("[1,2]"))
                .isInstanceOf(InvalidTraceRequestException.class).hasMessageContaining("objet JSON");
    }

    @Test
    void rejectsPayloadLongerThanConfiguredLimit() {
        assertThatThrownBy(() -> normalizer.normalize("{\"notes\":\"" + "x".repeat(80) + "\"}"))
                .isInstanceOf(InvalidTraceRequestException.class).hasMessageContaining("trop long");
    }
}
