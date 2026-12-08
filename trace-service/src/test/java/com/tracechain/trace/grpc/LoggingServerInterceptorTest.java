package com.tracechain.trace.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tracechain.grpc.trace.v1.TraceServiceGrpc;
import com.tracechain.grpc.trace.v1.VerifyChainRequest;
import com.tracechain.trace.support.EmbeddedPostgresSupport;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.grpc.client.GrpcChannelFactory;

/** L'intercepteur doit journaliser aussi les appels en erreur (statut produit par @GrpcAdvice). */
@SpringBootTest
@AutoConfigureTestGrpcTransport
@ExtendWith(OutputCaptureExtension.class)
class LoggingServerInterceptorTest extends EmbeddedPostgresSupport {

    @Autowired
    private GrpcChannelFactory channels;

    @Test
    void failedCallIsLoggedWithItsStatus(CapturedOutput output) {
        TraceServiceGrpc.TraceServiceBlockingStub stub =
                TraceServiceGrpc.newBlockingStub(channels.createChannel("trace-service"));

        assertThatThrownBy(() -> stub.verifyChain(VerifyChainRequest.newBuilder().setLotId("lot-inconnu").build()))
                .isInstanceOf(StatusRuntimeException.class);

        assertThat(output.getOut()).contains("gRPC tracechain.trace.v1.TraceService/VerifyChain -> NOT_FOUND");
    }
}
