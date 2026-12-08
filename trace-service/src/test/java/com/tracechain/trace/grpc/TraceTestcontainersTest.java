package com.tracechain.trace.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.grpc.trace.v1.EventType;
import com.tracechain.grpc.trace.v1.RecordEventRequest;
import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Même scénario sur l'image Docker de production (postgres:17-alpine) via Testcontainers.
 * Ignoré automatiquement si aucun moteur Docker n'est disponible (exécuté en CI).
 */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@Testcontainers(disabledWithoutDocker = true)
class TraceTestcontainersTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private GrpcChannelFactory channels;

    @Test
    void recordAndVerifyOnProductionPostgresImage() {
        TraceServiceGrpc.TraceServiceBlockingStub stub =
                TraceServiceGrpc.newBlockingStub(channels.createChannel("trace-service"));
        for (EventType type : new EventType[] {EventType.EVENT_TYPE_WEAVING, EventType.EVENT_TYPE_DYEING}) {
            stub.recordEvent(RecordEventRequest.newBuilder().setLotId("tc-1").setType(type).setPayload("{}").build());
        }

        assertThat(stub.verifyChain(VerifyChainRequest.newBuilder().setLotId("tc-1").build()).getValid()).isTrue();
    }
}
