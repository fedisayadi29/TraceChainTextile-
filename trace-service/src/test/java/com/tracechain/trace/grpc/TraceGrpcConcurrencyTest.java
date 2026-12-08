package com.tracechain.trace.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.grpc.trace.v1.EventType;
import com.tracechain.grpc.trace.v1.GetHistoryRequest;
import com.tracechain.grpc.trace.v1.RecordEventRequest;
import com.tracechain.grpc.trace.v1.TraceEvent;
import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import com.tracechain.grpc.trace.v1.VerifyChainResponse;
import com.tracechain.trace.support.EmbeddedPostgresSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;

/** N appels RecordEvent simultanés sur le même lot : la chaîne doit rester linéaire et valide. */
@SpringBootTest
@AutoConfigureTestGrpcTransport
class TraceGrpcConcurrencyTest extends EmbeddedPostgresSupport {

    private static final int CONCURRENT_CALLS = 24;

    @Autowired
    private GrpcChannelFactory channels;

    @Test
    void concurrentWritesOnSameLotKeepAValidLinearChain() throws Exception {
        TraceServiceGrpc.TraceServiceBlockingStub stub =
                TraceServiceGrpc.newBlockingStub(channels.createChannel("trace-service"));
        String lot = "lot-concurrent";
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<TraceEvent>> results = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_CALLS)) {
            for (int i = 0; i < CONCURRENT_CALLS; i++) {
                int index = i;
                results.add(pool.submit(() -> {
                    startSignal.await();
                    return stub.withDeadlineAfter(30, TimeUnit.SECONDS).recordEvent(RecordEventRequest.newBuilder()
                            .setLotId(lot)
                            .setType(EventType.EVENT_TYPE_QUALITY_CHECK)
                            .setPayload("{\"call\":" + index + "}")
                            .build()).getEvent();
                }));
            }
            // Tous les appels partent en même temps, y compris la création de la tête de chaîne
            startSignal.countDown();
            for (Future<TraceEvent> result : results) {
                result.get(60, TimeUnit.SECONDS);
            }
        }

        List<TraceEvent> history = new ArrayList<>();
        stub.getHistory(GetHistoryRequest.newBuilder().setLotId(lot).build()).forEachRemaining(history::add);
        assertThat(history).hasSize(CONCURRENT_CALLS);
        assertThat(history).extracting(TraceEvent::getSequence)
                .containsExactlyElementsOf(java.util.stream.LongStream.range(0, CONCURRENT_CALLS).boxed().toList());
        for (int i = 1; i < history.size(); i++) {
            assertThat(history.get(i).getPreviousHash()).isEqualTo(history.get(i - 1).getHash());
        }

        VerifyChainResponse verification = stub.verifyChain(VerifyChainRequest.newBuilder().setLotId(lot).build());
        assertThat(verification.getValid()).isTrue();
        assertThat(verification.getCheckedEvents()).isEqualTo(CONCURRENT_CALLS);
    }
}
