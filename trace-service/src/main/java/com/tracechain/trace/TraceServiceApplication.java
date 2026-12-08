package com.tracechain.trace;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Point d'entrée du trace-service (serveur gRPC + Actuator HTTP). */
@SpringBootApplication
@ConfigurationPropertiesScan
public class TraceServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TraceServiceApplication.class, args);
    }
}
