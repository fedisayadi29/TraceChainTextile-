package com.tracechain.passport.service;

import com.tracechain.passport.client.trace.ChainCheck;
import com.tracechain.passport.client.trace.TraceClient;
import com.tracechain.passport.client.trace.TraceEventView;
import com.tracechain.passport.dto.IntegrityResponse;
import com.tracechain.passport.dto.TimelineEvent;
import com.tracechain.passport.dto.TimelineResponse;
import com.tracechain.passport.exception.ResourceNotFoundException;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.repository.LotRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Lecture de la chaîne d'un lot : timeline (GetHistory en streaming) et intégrité (VerifyChain). */
@Service
public class TraceabilityService {

    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() { };

    private final LotRepository lotRepository;
    private final TraceClient traceClient;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public TraceabilityService(LotRepository lotRepository, TraceClient traceClient, JsonMapper jsonMapper, Clock clock) {
        this.lotRepository = lotRepository;
        this.traceClient = traceClient;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public TimelineResponse timeline(Long lotId) {
        Lot lot = findLot(lotId);
        List<TimelineEvent> events = traceClient.history(lotId).stream().map(this::toTimelineEvent).toList();
        return new TimelineResponse(lotId, lot.getLotCode(), events);
    }

    public IntegrityResponse integrity(Long lotId) {
        findLot(lotId);
        ChainCheck check = traceClient.verify(lotId);
        return new IntegrityResponse(lotId, check.valid(), check.checkedEvents(), check.firstCorruptedIndex(),
                check.reason(), clock.instant());
    }

    /** Payload JSON du maillon relu comme objet (champs site, certificateStatus, reason...). */
    Map<String, Object> payloadOf(TraceEventView event) {
        return jsonMapper.readValue(event.payload(), JSON_OBJECT);
    }

    private TimelineEvent toTimelineEvent(TraceEventView event) {
        return new TimelineEvent(event.eventId(), event.type(), payloadOf(event), event.timestamp(), event.sequence(),
                event.previousHash(), event.hash());
    }

    private Lot findLot(Long lotId) {
        return lotRepository.findById(lotId).orElseThrow(() -> new ResourceNotFoundException("lot", lotId));
    }
}
