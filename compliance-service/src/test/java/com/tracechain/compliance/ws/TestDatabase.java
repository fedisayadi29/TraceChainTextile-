package com.tracechain.compliance.ws;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * Environnement des tests d'intégration : H2 en mémoire (mêmes migrations Flyway qu'en
 * production), identifiants générés à l'exécution, horloge figée au 2026-12-01 pour que les
 * certificats de démonstration gardent le même statut quelle que soit la date d'exécution.
 */
final class TestDatabase {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    private TestDatabase() {
    }

    static void register(DynamicPropertyRegistry registry) {
        String name = "compliance-" + UUID.randomUUID();
        registry.add("COMPLIANCE_DB_URL", () -> "jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1");
        registry.add("COMPLIANCE_DB_USER", () -> "test");
        registry.add("COMPLIANCE_DB_PASSWORD", () -> UUID.randomUUID().toString());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        }
    }
}
