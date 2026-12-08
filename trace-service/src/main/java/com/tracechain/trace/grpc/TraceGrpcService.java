package com.tracechain.trace.grpc;

import com.tracechain.grpc.trace.v1.GetHistoryRequest;
import com.tracechain.grpc.trace.v1.RecordEventRequest;
import com.tracechain.grpc.trace.v1.RecordEventResponse;
import com.tracechain.grpc.trace.v1.TraceEvent;
import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import com.tracechain.grpc.trace.v1.VerifyChainResponse;
import com.tracechain.trace.service.TraceEventService;
import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;

/**
 * Implémentation du contrat tracechain.trace.v1.TraceService. Les exceptions métier levées
 * ici sont traduites en statuts gRPC par {@link GrpcExceptionAdvice}.
 */
@GrpcService
public class TraceGrpcService extends TraceServiceGrpc.TraceServiceImplBase {

    private final TraceEventService traceEventService;
    private final TraceEventProtoMapper mapper;

    public TraceGrpcService(TraceEventService traceEventService, TraceEventProtoMapper mapper) {
        this.traceEventService = traceEventService;
        this.mapper = mapper;
    }

    @Override
    public void recordEvent(RecordEventRequest request, StreamObserver<RecordEventResponse> responseObserver) {
        var event = traceEventService.record(request.getLotId(), mapper.toDomain(request.getType()), request.getPayload());
        responseObserver.onNext(RecordEventResponse.newBuilder().setEvent(mapper.toProto(event)).build());
        responseObserver.onCompleted();
    }

    /** Streaming serveur : un message par maillon, dans l'ordre de la chaîne. */
    @Override
    public void getHistory(GetHistoryRequest request, StreamObserver<TraceEvent> responseObserver) {
        Long fromSequence = request.hasFromSequence() ? request.getFromSequence() : null;
        traceEventService.history(request.getLotId(), fromSequence)
                .forEach(event -> responseObserver.onNext(mapper.toProto(event)));
        responseObserver.onCompleted();
    }

    @Override
    public void verifyChain(VerifyChainRequest request, StreamObserver<VerifyChainResponse> responseObserver) {
        responseObserver.onNext(mapper.toProto(traceEventService.verify(request.getLotId())));
        responseObserver.onCompleted();
    }
}
