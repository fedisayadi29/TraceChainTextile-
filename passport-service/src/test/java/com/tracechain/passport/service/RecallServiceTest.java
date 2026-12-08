package com.tracechain.passport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tracechain.passport.client.trace.TraceCallException;
import com.tracechain.passport.client.trace.TraceClient;
import com.tracechain.passport.dto.RecallRequest;
import com.tracechain.passport.dto.RecallResponse;
import com.tracechain.passport.exception.ConflictException;
import com.tracechain.passport.mapper.RecallMapper;
import com.tracechain.passport.model.ChainEventType;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.LotStatus;
import com.tracechain.passport.model.Product;
import com.tracechain.passport.model.Recall;
import com.tracechain.passport.repository.LotRepository;
import com.tracechain.passport.repository.RecallRepository;
import io.grpc.Status;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Règles du rappel : un seul rappel, événement RECALL dans la chaîne avant toute écriture en base. */
@ExtendWith(MockitoExtension.class)
class RecallServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T11:00:00Z");

    @Mock
    private LotRepository lotRepository;
    @Mock
    private RecallRepository recallRepository;
    @Mock
    private TraceClient traceClient;
    @Mock
    private TransactionTemplate transactions;

    private RecallService service;
    private Lot lot;

    @BeforeEach
    void setUp() {
        service = new RecallService(lotRepository, recallRepository, Mappers.getMapper(RecallMapper.class), traceClient,
                transactions, JsonMapper.builder().build(), Clock.fixed(NOW, ZoneOffset.UTC));
        lot = new Lot("LOT-2026-004", new Product("CHM-LIN-003", "Chemise", "lin", NOW), 300, "TN", NOW);
        ReflectionTestUtils.setField(lot, "id", 4L);
    }

    /** Exécute réellement le rappel transactionnel (le TransactionTemplate est simulé). */
    @SuppressWarnings("unchecked")
    private void runTransactionsInline() {
        when(transactions.execute(any())).thenAnswer(inv -> inv.getArgument(0, TransactionCallback.class).doInTransaction(null));
    }

    @Test
    void recallRecordsTheChainEventThenMarksTheLotAndStoresTheRecall() {
        when(lotRepository.findById(4L)).thenReturn(Optional.of(lot));
        when(recallRepository.save(any(Recall.class))).thenAnswer(inv -> {
            Recall recall = inv.getArgument(0);
            ReflectionTestUtils.setField(recall, "id", 1L);
            return recall;
        });
        runTransactionsInline();

        RecallResponse response = service.recall(4L, new RecallRequest("Défaut de teinture"));

        verify(traceClient).record(4L, ChainEventType.RECALL, "{\"reason\":\"Défaut de teinture\"}");
        assertThat(lot.getStatus()).isEqualTo(LotStatus.RECALLED);
        assertThat(response).isEqualTo(new RecallResponse(1L, 4L, "Défaut de teinture", NOW));
    }

    @Test
    void alreadyRecalledLotIsAConflictAndTouchesNothing() {
        lot.recall();
        when(lotRepository.findById(4L)).thenReturn(Optional.of(lot));

        assertThatThrownBy(() -> service.recall(4L, new RecallRequest("Second rappel")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("déjà rappelé");
        verifyNoInteractions(traceClient, recallRepository, transactions);
    }

    @Test
    void traceFailureLeavesTheDatabaseUnchanged() {
        when(lotRepository.findById(4L)).thenReturn(Optional.of(lot));
        when(traceClient.record(anyLong(), eq(ChainEventType.RECALL), anyString()))
                .thenThrow(new TraceCallException(Status.Code.UNAVAILABLE, "arrêté", null));

        assertThatThrownBy(() -> service.recall(4L, new RecallRequest("Défaut de teinture")))
                .isInstanceOf(TraceCallException.class);
        assertThat(lot.getStatus()).isEqualTo(LotStatus.IN_PRODUCTION);
        verify(recallRepository, never()).save(any());
        verifyNoInteractions(transactions);
    }
}
