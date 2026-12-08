package com.tracechain.passport.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Enregistre le trace-service simulé : le serveur gRPC in-process des tests le publie. */
@TestConfiguration(proxyBeanMethods = false)
public class FakeTraceConfig {

    @Bean
    public FakeTraceService fakeTraceService() {
        return new FakeTraceService();
    }
}
