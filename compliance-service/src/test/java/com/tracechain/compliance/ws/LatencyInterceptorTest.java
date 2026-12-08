package com.tracechain.compliance.ws;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class LatencyInterceptorTest {

    @Test
    void configuredLatencyDelaysTheRequest() throws Exception {
        LatencyInterceptor interceptor = new LatencyInterceptor(Duration.ofMillis(150));

        long start = System.nanoTime();
        boolean proceed = interceptor.handleRequest(null, null);

        assertThat(proceed).isTrue();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(150));
    }

    @Test
    void zeroLatencyDoesNotWait() throws Exception {
        LatencyInterceptor interceptor = new LatencyInterceptor(Duration.ZERO);

        long start = System.nanoTime();
        interceptor.handleRequest(null, null);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(50));
    }
}
