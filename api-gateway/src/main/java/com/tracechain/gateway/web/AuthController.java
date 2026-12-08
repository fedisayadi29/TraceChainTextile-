package com.tracechain.gateway.web;

import com.tracechain.gateway.security.CredentialsService;
import com.tracechain.gateway.security.JwtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Émission d'un jeton JWT contre identifiant et mot de passe (POST /auth/token). */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final CredentialsService credentials;
    private final JwtService jwtService;

    public AuthController(CredentialsService credentials, JwtService jwtService) {
        this.credentials = credentials;
        this.jwtService = jwtService;
    }

    @PostMapping("/token")
    public Mono<TokenResponse> token(@Valid @RequestBody TokenRequest request) {
        // bcrypt est volontairement coûteux en CPU : exécuté hors de la boucle d'événements
        return Mono.fromCallable(() -> credentials.authenticate(request.username(), request.password()))
                .subscribeOn(Schedulers.boundedElastic())
                .map(role -> role.map(r -> jwtService.issue(request.username(), r))
                        .orElseThrow(InvalidCredentialsException::new))
                .map(issued -> new TokenResponse(issued.token(), "Bearer", issued.expiresIn(), issued.roles()));
    }

    public record TokenRequest(@NotBlank @Size(max = 64) String username, @NotBlank @Size(max = 128) String password) {
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, List<String> roles) {
    }
}
