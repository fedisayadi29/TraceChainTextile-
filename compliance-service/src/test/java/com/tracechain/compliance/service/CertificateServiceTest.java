package com.tracechain.compliance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.tracechain.compliance.exception.CertificateExpiredFault;
import com.tracechain.compliance.exception.CertificateNotFoundFault;
import com.tracechain.compliance.model.Certificate;
import com.tracechain.compliance.repository.CertificateRepository;
import com.tracechain.soap.compliance.v1.FaultCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CertificateServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    @Mock
    private CertificateRepository certificates;

    private CertificateService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new CertificateService(certificates, clock);
    }

    private void stored(String id, LocalDate expiry, boolean revoked) {
        when(certificates.findById(id)).thenReturn(Optional.of(new Certificate(id, "Organisme", expiry, revoked)));
    }

    @Test
    void validCertificateIsReturned() {
        stored("GOTS-2026-0001", TODAY.plusMonths(6), false);

        assertThat(service.verify("GOTS-2026-0001").isRevoked()).isFalse();
    }

    @Test
    void certificateExpiringTodayIsStillValid() {
        stored("OEKO-2026-0001", TODAY, false);

        assertThat(service.verify("OEKO-2026-0001").getExpiryDate()).isEqualTo(TODAY);
    }

    @Test
    void expiredCertificateRaisesCertificateExpiredFault() {
        stored("OEKO-2023-0007", TODAY.minusDays(1), false);

        assertThatThrownBy(() -> service.verify("OEKO-2023-0007"))
                .isInstanceOfSatisfying(CertificateExpiredFault.class, fault -> {
                    assertThat(fault.getCode()).isEqualTo(FaultCode.CERTIFICATE_EXPIRED);
                    assertThat(fault.getReference()).isEqualTo("OEKO-2023-0007");
                    assertThat(fault.getMessage()).contains("expiré le 2026-11-30");
                });
    }

    @Test
    void unknownCertificateRaisesCertificateNotFoundFault() {
        when(certificates.findById("FAKE-0000")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify("FAKE-0000"))
                .isInstanceOfSatisfying(CertificateNotFoundFault.class,
                        fault -> assertThat(fault.getCode()).isEqualTo(FaultCode.CERTIFICATE_NOT_FOUND));
    }

    @Test
    void revokedCertificateIsReturnedAsRevokedRatherThanAFault() {
        stored("GOTS-2024-0042", TODAY.plusMonths(2), true);

        assertThat(service.verify("GOTS-2024-0042").isRevoked()).isTrue();
    }
}
