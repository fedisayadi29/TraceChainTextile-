package com.tracechain.gateway.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.gateway.config.GatewaySecurityProperties;
import com.tracechain.gateway.support.TestSecrets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class CredentialsServiceTest {

    /** Coût bcrypt minimal pour garder le test rapide (la production utilise le coût 10). */
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final String manufacturerPassword = TestSecrets.randomPassword();
    private final String auditorPassword = TestSecrets.randomPassword();

    private final CredentialsService service = new CredentialsService(new GatewaySecurityProperties(
            new GatewaySecurityProperties.Jwt(TestSecrets.randomBase64Key(48), Duration.ofMinutes(60), "tracechain-gateway",
                    Duration.ofSeconds(5)),
            List.of(new GatewaySecurityProperties.DemoUser("fabricant", encoder.encode(manufacturerPassword), Role.MANUFACTURER),
                    new GatewaySecurityProperties.DemoUser("auditeur", encoder.encode(auditorPassword), Role.AUDITOR)),
            new GatewaySecurityProperties.Cors(List.of("http://localhost:3000"))), encoder);

    @Test
    void correctCredentialsReturnTheUsersRole() {
        assertThat(service.authenticate("fabricant", manufacturerPassword)).contains(Role.MANUFACTURER);
        assertThat(service.authenticate("auditeur", auditorPassword)).contains(Role.AUDITOR);
    }

    @Test
    void wrongPasswordOrUnknownUserIsRejected() {
        assertThat(service.authenticate("fabricant", auditorPassword)).isEmpty();
        assertThat(service.authenticate("inconnu", manufacturerPassword)).isEmpty();
    }
}
