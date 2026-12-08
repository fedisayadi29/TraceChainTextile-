package com.tracechain.passport.support;

import org.springframework.test.context.DynamicPropertyRegistry;

/** Variables d'environnement obligatoires du service, communes à tous les tests d'intégration. */
public final class TestEnvironment {

    private TestEnvironment() {
    }

    /**
     * Les tests qui appellent réellement trace ou compliance remplacent ces cibles (transport
     * gRPC in-process, serveur SOAP simulé).
     */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("TRACE_GRPC_HOST", () -> "localhost");
        registry.add("TRACE_GRPC_PORT", () -> "9");
        registry.add("COMPLIANCE_SOAP_URI", () -> "http://localhost:9/ws");
        registry.add("PUBLIC_PASSPORT_BASE_URL", () -> "http://localhost:3000/p");
        // Le serveur gRPC n'existe qu'en test (trace-service simulé) : jamais de port fixe
        registry.add("spring.grpc.server.port", () -> "0");
    }
}
