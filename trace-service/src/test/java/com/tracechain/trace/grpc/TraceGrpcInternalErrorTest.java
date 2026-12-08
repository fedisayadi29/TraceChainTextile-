package com.tracechain.trace.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import com.tracechain.trace.service.TraceEventService;
import com.tracechain.trace.support.EmbeddedPostgresSupport;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Une panne inattendue devient INTERNAL, sans fuite du message technique vers le client. */
@SpringBootTest
@AutoConfigureTestGrpcTransport
class TraceGrpcInternalErrorTest extends EmbeddedPostgresSupport {

    @MockitoBean
    private TraceEventService traceEventService;

    @Autowired
    private GrpcChannelFactory channels;

    @Test
    void unexpectedFailureIsMappedToInternal() {
        when(traceEventService.verify(anyString()))
                .thenThrow(new IllegalStateException("connexion JDBC perdue (détail interne)"));
        TraceServiceGrpc.TraceServiceBlockingStub stub =
                TraceServiceGrpc.newBlockingStub(channels.createChannel("trace-service"));

        assertThatThrownBy(() -> stub.verifyChain(VerifyChainRequest.newBuilder().setLotId("42").build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INTERNAL);
                    assertThat(e.getStatus().getDescription()).isEqualTo("erreur interne du trace-service");
                });
    }
}
