package com.tracechain.trace.service;

import com.tracechain.trace.config.TraceProperties;
import com.tracechain.trace.exception.InvalidTraceRequestException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Valide le payload (objet JSON) et le réécrit sous forme compacte : deux payloads
 * équivalents mais formatés différemment donnent ainsi le même texte, donc le même hachage.
 */
@Component
public class PayloadNormalizer {

    private final JsonMapper jsonMapper;
    private final int maxLength;

    public PayloadNormalizer(JsonMapper jsonMapper, TraceProperties properties) {
        this.jsonMapper = jsonMapper;
        this.maxLength = properties.payloadMaxLength();
    }

    public String normalize(String rawPayload) {
        if (rawPayload == null || rawPayload.isBlank()) {
            throw new InvalidTraceRequestException("payload obligatoire (objet JSON)");
        }
        JsonNode node;
        try {
            node = jsonMapper.readTree(rawPayload);
        } catch (JacksonException e) {
            throw new InvalidTraceRequestException("payload n'est pas un JSON valide");
        }
        if (!node.isObject()) {
            throw new InvalidTraceRequestException("payload doit être un objet JSON");
        }
        String compact = jsonMapper.writeValueAsString(node);
        if (compact.length() > maxLength) {
            throw new InvalidTraceRequestException("payload trop long : " + compact.length()
                    + " caractères (maximum " + maxLength + ")");
        }
        return compact;
    }
}
