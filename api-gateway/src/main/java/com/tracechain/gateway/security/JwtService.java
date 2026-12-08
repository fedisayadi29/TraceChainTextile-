package com.tracechain.gateway.security;

import com.tracechain.gateway.config.GatewaySecurityProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Émission des jetons HS256 : sujet, rôle, émetteur, dates d'émission et d'expiration. */
@Service
public class JwtService {

    /** Revendication portant les rôles, lue par le convertisseur d'autorités. */
    public static final String ROLES_CLAIM = "roles";

    private final JwtEncoder encoder;
    private final GatewaySecurityProperties.Jwt settings;
    private final Clock clock;

    public JwtService(JwtEncoder encoder, GatewaySecurityProperties properties, Clock clock) {
        this.encoder = encoder;
        this.settings = properties.jwt();
        this.clock = clock;
    }

    public IssuedToken issue(String username, Role role) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(settings.issuer())
                .subject(username)
                .issuedAt(now)
                .expiresAt(now.plus(settings.ttl()))
                .claim(ROLES_CLAIM, List.of(role.name()))
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new IssuedToken(token, settings.ttl().toSeconds(), List.of(role.name()));
    }

    /**
     * @param token     jeton signé
     * @param expiresIn durée de validité en secondes
     * @param roles     rôles portés par le jeton
     */
    public record IssuedToken(String token, long expiresIn, List<String> roles) {
    }
}
