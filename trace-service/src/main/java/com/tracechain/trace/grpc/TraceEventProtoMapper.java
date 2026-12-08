package com.tracechain.trace.grpc;

import com.google.protobuf.Timestamp;
import com.tracechain.grpc.trace.v1.EventType;
import com.tracechain.grpc.trace.v1.VerifyChainResponse;
import com.tracechain.trace.exception.InvalidTraceRequestException;
import com.tracechain.trace.model.TraceEvent;
import com.tracechain.trace.model.TraceEventType;
import com.tracechain.trace.service.ChainVerification;
import org.springframework.stereotype.Component;

/** Conversion entre le modèle du service et les messages générés depuis trace.proto. */
@Component
public class TraceEventProtoMapper {

    public com.tracechain.grpc.trace.v1.TraceEvent toProto(TraceEvent event) {
        return com.tracechain.grpc.trace.v1.TraceEvent.newBuilder()
                .setEventId(event.getId().toString())
                .setLotId(event.getLotId())
                .setType(toProto(event.getType()))
                .setPayload(event.getPayload())
                .setTimestamp(Timestamp.newBuilder()
                        .setSeconds(event.getRecordedAt().getEpochSecond())
                        .setNanos(event.getRecordedAt().getNano()))
                .setPreviousHash(event.getPreviousHash())
                .setHash(event.getHash())
                .setSequence(event.getSequence())
                .build();
    }

    public VerifyChainResponse toProto(ChainVerification verification) {
        VerifyChainResponse.Builder builder = VerifyChainResponse.newBuilder()
                .setValid(verification.valid())
                .setCheckedEvents(verification.checkedEvents());
        verification.firstCorruptedIndex().ifPresent(builder::setFirstCorruptedIndex);
        if (verification.reason() != null) {
            builder.setReason(verification.reason());
        }
        return builder.build();
    }

    public TraceEventType toDomain(EventType type) {
        return switch (type) {
            case EVENT_TYPE_WEAVING -> TraceEventType.WEAVING;
            case EVENT_TYPE_DYEING -> TraceEventType.DYEING;
            case EVENT_TYPE_SEWING -> TraceEventType.SEWING;
            case EVENT_TYPE_QUALITY_CHECK -> TraceEventType.QUALITY_CHECK;
            case EVENT_TYPE_SHIPPING -> TraceEventType.SHIPPING;
            case EVENT_TYPE_RECALL -> TraceEventType.RECALL;
            case EVENT_TYPE_UNSPECIFIED, UNRECOGNIZED ->
                    throw new InvalidTraceRequestException("type d'événement obligatoire (EVENT_TYPE_UNSPECIFIED refusé)");
        };
    }

    private EventType toProto(TraceEventType type) {
        return switch (type) {
            case WEAVING -> EventType.EVENT_TYPE_WEAVING;
            case DYEING -> EventType.EVENT_TYPE_DYEING;
            case SEWING -> EventType.EVENT_TYPE_SEWING;
            case QUALITY_CHECK -> EventType.EVENT_TYPE_QUALITY_CHECK;
            case SHIPPING -> EventType.EVENT_TYPE_SHIPPING;
            case RECALL -> EventType.EVENT_TYPE_RECALL;
        };
    }
}
