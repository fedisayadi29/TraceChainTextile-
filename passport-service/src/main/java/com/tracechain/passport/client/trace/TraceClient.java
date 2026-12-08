package com.tracechain.passport.client.trace;

import com.tracechain.grpc.trace.v1.EventType;
import com.tracechain.grpc.trace.v1.GetHistoryRequest;
import com.tracechain.grpc.trace.v1.RecordEventRequest;
import com.tracechain.grpc.trace.v1.TraceEvent;
import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import com.tracechain.grpc.trace.v1.VerifyChainResponse;
import com.tracechain.passport.config.IntegrationProperties;
import com.tracechain.passport.model.ChainEventType;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Client gRPC du trace-service. Chaque appel reçoit sa propre deadline (withDeadlineAfter) ;
 * un statut gRPC d'échec devient une {@link TraceCallException}.
 */
@Component
public class TraceClient {

    private final TraceServiceGrpc.TraceServiceBlockingStub stub;
    private final long deadlineMillis;

    public TraceClient(TraceServiceGrpc.TraceServiceBlockingStub traceStub, IntegrationProperties properties) {
        this.stub = traceStub;
        this.deadlineMillis = properties.trace().deadline().toMillis();
    }

    /** RecordEvent (unaire) : ajoute un maillon à la chaîne du lot. */
    public TraceEventView record(long lotId, ChainEventType type, String payload) {
        return call(() -> toView(deadlined().recordEvent(RecordEventRequest.newBuilder()
                .setLotId(Long.toString(lotId))
                .setType(EventType.valueOf("EVENT_TYPE_" + type.name()))
                .setPayload(payload)
                .build()).getEvent()));
    }

    /**
     * GetHistory (streaming serveur) : les messages sont consommés un à un puis agrégés.
     * Lot sans événement (NOT_FOUND côté trace) : historique vide.
     */
    public List<TraceEventView> history(long lotId) {
        try {
            return call(() -> {
                List<TraceEventView> events = new ArrayList<>();
                Iterator<TraceEvent> stream = deadlined().getHistory(
                        GetHistoryRequest.newBuilder().setLotId(Long.toString(lotId)).build());
                stream.forEachRemaining(event -> events.add(toView(event)));
                return events;
            });
        } catch (TraceCallException e) {
            if (e.code() == Status.Code.NOT_FOUND) {
                return List.of();
            }
            throw e;
        }
    }

    /** VerifyChain (unaire). Lot sans événement : chaîne vide, considérée intègre. */
    public ChainCheck verify(long lotId) {
        try {
            return call(() -> {
                VerifyChainResponse response = deadlined().verifyChain(
                        VerifyChainRequest.newBuilder().setLotId(Long.toString(lotId)).build());
                return new ChainCheck(response.getValid(), response.getCheckedEvents(),
                        response.hasFirstCorruptedIndex() ? response.getFirstCorruptedIndex() : null,
                        response.hasReason() ? response.getReason() : null);
            });
        } catch (TraceCallException e) {
            if (e.code() == Status.Code.NOT_FOUND) {
                return ChainCheck.empty();
            }
            throw e;
        }
    }

    /** Nouvelle deadline à chaque appel : elle court à partir de maintenant. */
    private TraceServiceGrpc.TraceServiceBlockingStub deadlined() {
        return stub.withDeadlineAfter(deadlineMillis, TimeUnit.MILLISECONDS);
    }

    private static <T> T call(Supplier<T> grpcCall) {
        try {
            return grpcCall.get();
        } catch (StatusRuntimeException e) {
            throw new TraceCallException(e.getStatus().getCode(), e.getStatus().getDescription(), e);
        }
    }

    private static TraceEventView toView(TraceEvent event) {
        return new TraceEventView(event.getEventId(),
                ChainEventType.valueOf(event.getType().name().substring("EVENT_TYPE_".length())),
                event.getPayload(),
                Instant.ofEpochSecond(event.getTimestamp().getSeconds(), event.getTimestamp().getNanos()),
                event.getSequence(), event.getPreviousHash(), event.getHash());
    }
}
