package com.tracechain.compliance.service;

import com.tracechain.compliance.exception.CertificateExpiredFault;
import com.tracechain.compliance.exception.CertificateNotFoundFault;
import com.tracechain.compliance.model.Certificate;
import com.tracechain.compliance.repository.CertificateRepository;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Règles de vérification : inconnu -> CERTIFICATE_NOT_FOUND ; expiré -> CERTIFICATE_EXPIRED ;
 * sinon réponse, avec valid=false si l'organisme a révoqué le certificat.
 */
@Service
public class CertificateService {

    private final CertificateRepository certificates;
    private final Clock clock;

    public CertificateService(CertificateRepository certificates, Clock clock) {
        this.certificates = certificates;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Certificate verify(String certificateId) {
        Certificate certificate = certificates.findById(certificateId)
                .orElseThrow(() -> new CertificateNotFoundFault(certificateId));
        if (certificate.isExpiredOn(LocalDate.now(clock))) {
            throw new CertificateExpiredFault(certificateId, certificate.getExpiryDate());
        }
        return certificate;
    }
}
