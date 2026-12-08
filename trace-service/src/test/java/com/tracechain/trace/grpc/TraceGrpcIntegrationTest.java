package com.tracechain.trace.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tracechain.grpc.trace.v1.EventType;
import com.tracechain.grpc.trace.v1.GetHistoryRequest;
import com.tracechain.grpc.trace.v1.RecordEventRequest;
import com.tracechain.grpc.trace.v1.TraceEvent;
import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import com.tracechain.grpc.trace.v1.VerifyChainResponse;
import com.tracechain.trace.service.HashCalculator;
import com.tracechain.trace.support.EmbeddedPostgresSupport;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/** Intégration gRPC complète : serveur in-process, vraie base PostgreSQL, migrations Flyway. */
@SpringBootTest
@AutoConfigureTestGrpcTransport
class TraceGrpcIntegrationTest extends EmbeddedPostgresSupport {

    @Autowired
    private GrpcChannelFactory channels;
    @Autowired
    private JdbcTemplate jdbc;

    private TraceServiceGrpc.TraceServiceBlockingStub stub;

    @BeforeEach
    void setUp() {
        stub = TraceServiceGrpc.newBlockingStub(channels.createChannel("trace-service"))
                .withDeadlineAfter(5, TimeUnit.SECONDS);
    }

    /** Identifiant de lot unique par test : les tests partagent la même base. */
    private static String newLotId() {
        return "lot-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private TraceEvent record(String lotId, EventType type, String payload) {
        return stub.recordEvent(RecordEventRequest.newBuilder()
                .setLotId(lotId).setType(type).setPayload(payload).build()).getEvent();
    }

    private static Status.Code codeOf(Runnable call) {
        try {
            call.run();
        } catch (StatusRuntimeException e) {
            return e.getStatus().getCode();
        }
        throw new AssertionError("un StatusRuntimeException était attendu");
    }

    @Test
    void recordEventBuildsAHashChainStartingFromGenesis() {
        String lot = newLotId();

        TraceEvent first = record(lot, EventType.EVENT_TYPE_WEAVING, "{\"site\":\"Monastir\"}");
        TraceEvent second = record(lot, EventType.EVENT_TYPE_DYEING, "{\"site\":\"Ksar Hellal\"}");
        TraceEvent third = record(lot, EventType.EVENT_TYPE_SEWING, "{\"site\":\"Sousse\"}");

        assertThat(first.getSequence()).isZero();
        assertThat(first.getPreviousHash()).isEqualTo(HashCalculator.GENESIS);
        assertThat(second.getPreviousHash()).isEqualTo(first.getHash());
        assertThat(third.getPreviousHash()).isEqualTo(second.getHash());
        assertThat(third.getSequence()).isEqualTo(2);
        assertThat(first.getEventId()).isNotBlank();
        assertThat(first.getTimestamp().getSeconds()).isPositive();
    }

    @Test
    void getHistoryStreamsEveryEventInChainOrder() {
        String lot = newLotId();
        record(lot, EventType.EVENT_TYPE_WEAVING, "{}");
        record(lot, EventType.EVENT_TYPE_DYEING, "{}");
        record(lot, EventType.EVENT_TYPE_QUALITY_CHECK, "{}");

        List<TraceEvent> streamed = new ArrayList<>();
        stub.getHistory(GetHistoryRequest.newBuilder().setLotId(lot).build()).forEachRemaining(streamed::add);

        assertThat(streamed).extracting(TraceEvent::getSequence).containsExactly(0L, 1L, 2L);
        assertThat(streamed).extracting(TraceEvent::getType).containsExactly(
                EventType.EVENT_TYPE_WEAVING, EventType.EVENT_TYPE_DYEING, EventType.EVENT_TYPE_QUALITY_CHECK);
    }

    @Test
    void getHistoryHonoursOptionalFromSequence() {
        String lot = newLotId();
        record(lot, EventType.EVENT_TYPE_WEAVING, "{}");
        record(lot, EventType.EVENT_TYPE_DYEING, "{}");
        record(lot, EventType.EVENT_TYPE_SEWING, "{}");

        List<TraceEvent> streamed = new ArrayList<>();
        stub.getHistory(GetHistoryRequest.newBuilder().setLotId(lot).setFromSequence(1).build())
                .forEachRemaining(streamed::add);

        assertThat(streamed).extracting(TraceEvent::getSequence).containsExactly(1L, 2L);
    }

    @Test
    void verifyChainDetectsTamperingAndRecordEventThenFailsPrecondition() {
        String lot = newLotId();
        record(lot, EventType.EVENT_TYPE_WEAVING, "{\"site\":\"Monastir\"}");
        record(lot, EventType.EVENT_TYPE_DYEING, "{\"site\":\"Ksar Hellal\"}");
        record(lot, EventType.EVENT_TYPE_SEWING, "{\"site\":\"Sousse\"}");

        VerifyChainResponse before = stub.verifyChain(VerifyChainRequest.newBuilder().setLotId(lot).build());
        assertThat(before.getValid()).isTrue();
        assertThat(before.getCheckedEvents()).isEqualTo(3);
        assertThat(before.hasFirstCorruptedIndex()).isFalse();

        // Même altération que scripts/tamper.sql : le lieu de fabrication du maillon 1 est falsifié
        jdbc.update("UPDATE trace_event SET payload = (payload::jsonb || '{\"site\":\"Usine non declaree\"}'::jsonb)::text"
                + " WHERE lot_id = ? AND sequence = 1", lot);

        VerifyChainResponse after = stub.verifyChain(VerifyChainRequest.newBuilder().setLotId(lot).build());
        assertThat(after.getValid()).isFalse();
        assertThat(after.getFirstCorruptedIndex()).isEqualTo(1);
        assertThat(after.getReason()).contains("altéré");

        assertThat(codeOf(() -> record(lot, EventType.EVENT_TYPE_SHIPPING, "{}")))
                .isEqualTo(Status.Code.FAILED_PRECONDITION);
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThat(codeOf(() -> record("", EventType.EVENT_TYPE_WEAVING, "{}")))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> record(newLotId(), EventType.EVENT_TYPE_UNSPECIFIED, "{}")))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> record(newLotId(), EventType.EVENT_TYPE_WEAVING, "pas du json")))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
        assertThat(codeOf(() -> stub.verifyChain(VerifyChainRequest.newBuilder().setLotId("a b").build())))
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void invalidArgumentCarriesAReadableDescription() {
        assertThatThrownBy(() -> record(newLotId(), EventType.EVENT_TYPE_WEAVING, "[1]"))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getDescription()).contains("objet JSON"));
    }

    @Test
    void unknownLotIsNotFoundForHistoryAndVerification() {
        String unknown = newLotId();

        assertThat(codeOf(() -> stub.getHistory(GetHistoryRequest.newBuilder().setLotId(unknown).build())
                .forEachRemaining(event -> { })))
                .isEqualTo(Status.Code.NOT_FOUND);
        assertThat(codeOf(() -> stub.verifyChain(VerifyChainRequest.newBuilder().setLotId(unknown).build())))
                .isEqualTo(Status.Code.NOT_FOUND);
    }
}
