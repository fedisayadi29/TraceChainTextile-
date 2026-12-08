package com.tracechain.passport.support;

import com.google.protobuf.Timestamp;
import com.tracechain.grpc.trace.v1.GetHistoryRequest;
import com.tracechain.grpc.trace.v1.RecordEventRequest;
import com.tracechain.grpc.trace.v1.RecordEventResponse;
import com.tracechain.grpc.trace.v1.TraceEvent;
import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import com.tracechain.grpc.trace.v1.VerifyChainResponse;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * trace-service simulé, servi par le serveur gRPC in-process des tests : chaîne en mémoire
 * par lot, et modes de panne pilotables (UNAVAILABLE, lenteur au-delà de la deadline).
 */
public class FakeTraceService extends TraceServiceGrpc.TraceServiceImplBase {

    /** Comportement simulé du trace-service. */
    public enum Mode { NORMAL, UNAVAILABLE, SLOW }

    private final Map<String, List<TraceEvent>> chains = new ConcurrentHashMap<>();
    private volatile Mode mode = Mode.NORMAL;
    private volatile long slowMillis;

    public void normal() {
        mode = Mode.NORMAL;
    }

    public void unavailable() {
        mode = Mode.UNAVAILABLE;
    }

    public void slow(long millis) {
        slowMillis = millis;
        mode = Mode.SLOW;
    }

    /** Événements reçus pour un lot (pour vérifier ce que le passport-service a envoyé). */
    public List<TraceEvent> events(long lotId) {
        return chains.getOrDefault(Long.toString(lotId), List.of());
    }

    @Override
    public synchronized void recordEvent(RecordEventRequest request, StreamObserver<RecordEventResponse> observer) {
        if (failed(observer)) {
            return;
        }
        List<TraceEvent> chain = chains.computeIfAbsent(request.getLotId(), id -> new ArrayList<>());
        Instant now = Instant.now();
        TraceEvent event = TraceEvent.newBuilder()
                .setEventId(UUID.randomUUID().toString())
                .setLotId(request.getLotId())
                .setType(request.getType())
                .setPayload(request.getPayload())
                .setTimestamp(Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()))
                .setPreviousHash(chain.isEmpty() ? "GENESIS" : chain.getLast().getHash())
                .setHash(String.format("%064x", chain.size() + 1L))
                .setSequence(chain.size())
                .build();
        chain.add(event);
        observer.onNext(RecordEventResponse.newBuilder().setEvent(event).build());
        observer.onCompleted();
    }

    @Override
    public void getHistory(GetHistoryRequest request, StreamObserver<TraceEvent> observer) {
        if (failed(observer)) {
            return;
        }
        List<TraceEvent> chain = chains.get(request.getLotId());
        if (chain == null) {
            observer.onError(Status.NOT_FOUND.withDescription("aucun événement").asRuntimeException());
            return;
        }
        chain.forEach(observer::onNext);
        observer.onCompleted();
    }

    @Override
    public void verifyChain(VerifyChainRequest request, StreamObserver<VerifyChainResponse> observer) {
        if (failed(observer)) {
            return;
        }
        List<TraceEvent> chain = chains.get(request.getLotId());
        if (chain == null) {
            observer.onError(Status.NOT_FOUND.withDescription("aucun événement").asRuntimeException());
            return;
        }
        observer.onNext(VerifyChainResponse.newBuilder().setValid(true).setCheckedEvents(chain.size()).build());
        observer.onCompleted();
    }

    /** Applique le mode de panne courant ; renvoie vrai si l'appel a été terminé en erreur. */
    private boolean failed(StreamObserver<?> observer) {
        if (mode == Mode.UNAVAILABLE) {
            observer.onError(Status.UNAVAILABLE.withDescription("trace-service arrêté (simulation)").asRuntimeException());
            return true;
        }
        if (mode == Mode.SLOW) {
            try {
                Thread.sleep(slowMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return false;
    }
}
