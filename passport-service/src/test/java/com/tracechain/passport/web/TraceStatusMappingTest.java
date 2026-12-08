package com.tracechain.passport.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.passport.client.trace.TraceCallException;
import io.grpc.Status;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;

/** Mappage des statuts gRPC du trace-service vers les codes HTTP renvoyés au client. */
class TraceStatusMappingTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @ParameterizedTest(name = "{0} -> HTTP {1}")
    @CsvSource({
            "NOT_FOUND,           404",
            "INVALID_ARGUMENT,    400",
            "DEADLINE_EXCEEDED,   504",
            "UNAVAILABLE,         503",
            "FAILED_PRECONDITION, 409",
            "INTERNAL,            502",
            "UNKNOWN,             502"
    })
    void grpcStatusIsMappedToHttp(Status.Code code, int httpStatus) {
        ProblemDetail problem = handler.traceCall(new TraceCallException(code, "simulation", null),
                new MockHttpServletRequest("POST", "/api/v1/lots/1/operations"));

        assertThat(problem.getStatus()).isEqualTo(httpStatus);
        assertThat(problem.getProperties()).containsEntry("grpcStatus", code.name());
        assertThat(problem.getInstance()).hasToString("/api/v1/lots/1/operations");
    }
}
