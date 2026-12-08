package com.tracechain.passport.client.compliance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tracechain.passport.client.compliance.ComplianceSoapClient.CertificateCheck;
import com.tracechain.passport.model.CertificateStatus;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ws.client.WebServiceIOException;

/**
 * Repli et circuit breaker avec de vraies instances Resilience4j (même politique que
 * application.yml, fenêtre réduite et attentes courtes pour le test) et un client SOAP simulé.
 */
class CertificateVerifierTest {

    private static final String CERT = "GOTS-2026-0001";

    private ComplianceSoapClient soapClient;
    private CircuitBreakerRegistry circuitBreakers;
    private CertificateVerifier verifier;

    @BeforeEach
    void setUp() {
        soapClient = mock(ComplianceSoapClient.class);
        circuitBreakers = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .recordExceptions(WebServiceIOException.class, ComplianceTechnicalException.class)
                .ignoreExceptions(CertificateRejectedException.class)
                .build());
        RetryRegistry retries = RetryRegistry.of(RetryConfig.custom()
                .maxAttempts(3)
                .intervalFunction(IntervalFunction.ofExponentialBackoff(Duration.ofMillis(1), 2))
                .retryExceptions(WebServiceIOException.class, ComplianceTechnicalException.class)
                .ignoreExceptions(CertificateRejectedException.class)
                .build());
        verifier = new CertificateVerifier(soapClient, circuitBreakers, retries);
    }

    private CircuitBreaker breaker() {
        return circuitBreakers.circuitBreaker(CertificateVerifier.INSTANCE);
    }

    @Test
    void validCertificateIsVerified() {
        when(soapClient.verify(CERT)).thenReturn(new CertificateCheck(true, "Organisme", LocalDate.of(2027, 6, 30)));

        assertThat(verifier.verify(CERT)).isEqualTo(CertificateStatus.VERIFIED);
    }

    @Test
    void revokedCertificateIsRejected() {
        when(soapClient.verify(CERT)).thenReturn(new CertificateCheck(false, "Organisme", LocalDate.of(2027, 6, 30)));

        assertThatThrownBy(() -> verifier.verify(CERT))
                .isInstanceOfSatisfying(CertificateRejectedException.class,
                        e -> assertThat(e.reason()).isEqualTo("CERTIFICATE_REVOKED"));
    }

    @Test
    void businessFaultIsNeitherRetriedNorCountedByTheBreaker() {
        when(soapClient.verify(CERT)).thenThrow(new CertificateRejectedException(CERT, "CERTIFICATE_EXPIRED", "expiré"));

        assertThatThrownBy(() -> verifier.verify(CERT)).isInstanceOf(CertificateRejectedException.class);
        verify(soapClient, times(1)).verify(CERT);
        assertThat(breaker().getMetrics().getNumberOfFailedCalls()).isZero();
    }

    @Test
    void technicalFailureIsRetriedThreeTimesThenFallsBackToUnverified() {
        when(soapClient.verify(CERT)).thenThrow(new WebServiceIOException("Connection refused"));

        assertThat(verifier.verify(CERT)).isEqualTo(CertificateStatus.CERTIFICATE_UNVERIFIED);
        verify(soapClient, times(3)).verify(CERT);
        assertThat(breaker().getMetrics().getNumberOfFailedCalls()).isEqualTo(3);
    }

    @Test
    void retryRecoversWhenTheSecondAttemptSucceeds() {
        when(soapClient.verify(CERT))
                .thenThrow(new WebServiceIOException("timeout"))
                .thenReturn(new CertificateCheck(true, "Organisme", LocalDate.of(2027, 6, 30)));

        assertThat(verifier.verify(CERT)).isEqualTo(CertificateStatus.VERIFIED);
        verify(soapClient, times(2)).verify(CERT);
    }

    @Test
    void breakerOpensAfterRepeatedFailuresThenShortCircuitsTheSoapCall() {
        when(soapClient.verify(CERT)).thenThrow(new WebServiceIOException("Connection refused"));
        assertThat(breaker().getState()).isEqualTo(CircuitBreaker.State.CLOSED);

        // 1er appel : 3 tentatives échouées ; 2e appel : la 4e tentative remplit la fenêtre (4 échecs / 4)
        verifier.verify(CERT);
        verifier.verify(CERT);
        assertThat(breaker().getState()).isEqualTo(CircuitBreaker.State.OPEN);

        org.mockito.Mockito.clearInvocations(soapClient);
        assertThat(verifier.verify(CERT)).isEqualTo(CertificateStatus.CERTIFICATE_UNVERIFIED);
        verify(soapClient, never()).verify(CERT);
    }
}
