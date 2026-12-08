package com.tracechain.passport.client.compliance;

import com.tracechain.passport.client.compliance.ComplianceSoapClient.CertificateCheck;
import com.tracechain.passport.model.CertificateStatus;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.ws.client.WebServiceClientException;

/**
 * Vérification résiliente d'un certificat : Retry (backoff exponentiel) autour du
 * CircuitBreaker, lui-même autour de l'appel SOAP (ordre par défaut de Resilience4j : chaque
 * tentative est comptée par le disjoncteur). Repli en cas de panne technique ou de disjoncteur
 * ouvert : CERTIFICATE_UNVERIFIED, jamais d'erreur 500. Un refus métier remonte tel quel.
 */
@Service
public class CertificateVerifier {

    /** Nom de l'instance dans resilience4j.circuitbreaker / resilience4j.retry. */
    public static final String INSTANCE = "compliance";
    private static final Logger log = LoggerFactory.getLogger(CertificateVerifier.class);

    private final ComplianceSoapClient soapClient;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    public CertificateVerifier(ComplianceSoapClient soapClient, CircuitBreakerRegistry circuitBreakers,
                               RetryRegistry retries) {
        this.soapClient = soapClient;
        this.circuitBreaker = circuitBreakers.circuitBreaker(INSTANCE);
        this.retry = retries.retry(INSTANCE);
    }

    /**
     * @return VERIFIED si l'organisme confirme le certificat, CERTIFICATE_UNVERIFIED en repli
     * @throws CertificateRejectedException certificat expiré, inconnu ou révoqué
     */
    public CertificateStatus verify(String certificateId) {
        Supplier<CertificateCheck> resilientCall = Retry.decorateSupplier(retry,
                CircuitBreaker.decorateSupplier(circuitBreaker, () -> soapClient.verify(certificateId)));
        CertificateCheck check;
        try {
            check = resilientCall.get();
        } catch (CallNotPermittedException e) {
            log.warn("Repli CERTIFICATE_UNVERIFIED pour {} : circuit breaker {} ouvert", certificateId, INSTANCE);
            return CertificateStatus.CERTIFICATE_UNVERIFIED;
        } catch (WebServiceClientException | ComplianceTechnicalException e) {
            log.warn("Repli CERTIFICATE_UNVERIFIED pour {} après {} tentative(s) : {}", certificateId,
                    retry.getRetryConfig().getMaxAttempts(), e.getMessage());
            return CertificateStatus.CERTIFICATE_UNVERIFIED;
        }
        if (!check.valid()) {
            throw new CertificateRejectedException(certificateId, "CERTIFICATE_REVOKED",
                    "certificat " + certificateId + " révoqué par " + check.issuer());
        }
        return CertificateStatus.VERIFIED;
    }
}
