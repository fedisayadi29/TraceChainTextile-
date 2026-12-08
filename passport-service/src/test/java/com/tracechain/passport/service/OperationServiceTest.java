package com.tracechain.passport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tracechain.passport.client.compliance.CertificateVerifier;
import com.tracechain.passport.client.trace.TraceClient;
import com.tracechain.passport.client.trace.TraceEventView;
import com.tracechain.passport.dto.OperationRequest;
import com.tracechain.passport.dto.OperationResponse;
import com.tracechain.passport.exception.ConflictException;
import com.tracechain.passport.model.CertificateStatus;
import com.tracechain.passport.model.ChainEventType;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.OperationType;
import com.tracechain.passport.model.Product;
import com.tracechain.passport.repository.LotRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class OperationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T11:00:00Z");

    @Mock
    private LotRepository lotRepository;
    @Mock
    private CertificateVerifier certificateVerifier;
    @Mock
    private TraceClient traceClient;
    @Mock
    private TransactionTemplate transactions;

    private OperationService service;
    private Lot lot;

    @BeforeEach
    void setUp() {
        service = new OperationService(lotRepository, certificateVerifier, traceClient, transactions,
                JsonMapper.builder().build());
        lot = new Lot("LOT-2026-002", new Product("TSH-COT-001", "T-shirt", "coton", NOW), 800, "TN", NOW);
    }

    private static TraceEventView recorded(ChainEventType type) {
        return new TraceEventView("e1", type, "{}", NOW, 0, "GENESIS", "a".repeat(64));
    }

    @Test
    void fallbackStatusIsReturnedAndWrittenIntoTheChainPayload() {
        when(lotRepository.findById(2L)).thenReturn(Optional.of(lot));
        when(certificateVerifier.verify("GOTS-2026-0001")).thenReturn(CertificateStatus.CERTIFICATE_UNVERIFIED);
        when(traceClient.record(eq(2L), eq(ChainEventType.DYEING), anyString())).thenReturn(recorded(ChainEventType.DYEING));

        OperationResponse response = service.record(2L,
                new OperationRequest(OperationType.DYEING, "Teinturerie - Ksar Hellal", "GOTS-2026-0001", null));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(traceClient).record(eq(2L), eq(ChainEventType.DYEING), payload.capture());
        assertThat(payload.getValue()).isEqualTo("{\"site\":\"Teinturerie - Ksar Hellal\",\"certificateId\":\"GOTS-2026-0001\","
                + "\"certificateStatus\":\"CERTIFICATE_UNVERIFIED\"}");
        assertThat(response.certificateStatus()).isEqualTo(CertificateStatus.CERTIFICATE_UNVERIFIED);
    }

    @Test
    void withoutCertificateTheComplianceServiceIsNotCalled() {
        when(lotRepository.findById(2L)).thenReturn(Optional.of(lot));
        when(traceClient.record(eq(2L), eq(ChainEventType.WEAVING), anyString())).thenReturn(recorded(ChainEventType.WEAVING));

        OperationResponse response = service.record(2L, new OperationRequest(OperationType.WEAVING, "Monastir", null, null));

        assertThat(response.certificateStatus()).isEqualTo(CertificateStatus.NOT_PROVIDED);
        verifyNoInteractions(certificateVerifier, transactions);
    }

    @Test
    void shippingUpdatesTheLotStatusInATransaction() {
        when(lotRepository.findById(2L)).thenReturn(Optional.of(lot));
        when(traceClient.record(eq(2L), eq(ChainEventType.SHIPPING), anyString())).thenReturn(recorded(ChainEventType.SHIPPING));

        service.record(2L, new OperationRequest(OperationType.SHIPPING, "Port de Rades", null, null));

        verify(transactions).executeWithoutResult(any());
    }

    @Test
    void recalledLotRefusesNewOperations() {
        lot.recall();
        when(lotRepository.findById(2L)).thenReturn(Optional.of(lot));

        assertThatThrownBy(() -> service.record(2L, new OperationRequest(OperationType.SEWING, "Sousse", null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("rappelé");
        verifyNoInteractions(certificateVerifier, traceClient);
    }
}
