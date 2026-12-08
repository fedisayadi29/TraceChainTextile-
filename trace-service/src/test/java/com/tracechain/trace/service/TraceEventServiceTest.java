package com.tracechain.trace.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tracechain.trace.config.TraceProperties;
import com.tracechain.trace.exception.ChainCorruptedException;
import com.tracechain.trace.exception.InvalidTraceRequestException;
import com.tracechain.trace.exception.LotHistoryNotFoundException;
import com.tracechain.trace.model.LotChain;
import com.tracechain.trace.model.TraceEvent;
import com.tracechain.trace.model.TraceEventType;
import com.tracechain.trace.repository.LotChainRepository;
import com.tracechain.trace.repository.TraceEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class TraceEventServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T09:30:00.123456Z");

    @Mock
    private TraceEventRepository eventRepository;
    @Mock
    private LotChainRepository chainRepository;

    private final HashCalculator calculator = new HashCalculator();
    private TraceEventService service;

    @BeforeEach
    void setUp() {
        service = new TraceEventService(eventRepository, chainRepository, calculator, new ChainVerifier(calculator),
                new PayloadNormalizer(JsonMapper.builder().build(), new TraceProperties(4096)),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /**
     * Tête de chaîne JPA simulée (son constructeur est réservé à JPA). Stubs « lenient » :
     * selon le scénario, le service s'arrête avant de lire le dernier hachage.
     */
    private static LotChain head(long lastSequence, String lastHash) {
        LotChain head = Mockito.mock(LotChain.class);
        Mockito.lenient().when(head.getLastSequence()).thenReturn(lastSequence);
        Mockito.lenient().when(head.getLastHash()).thenReturn(lastHash);
        return head;
    }

    @Test
    void firstEventChainsOnGenesisWithMillisecondTimestamp() {
        LotChain head = head(LotChain.NO_EVENT_SEQUENCE, HashCalculator.GENESIS);
        when(chainRepository.findForUpdate("12")).thenReturn(Optional.of(head));
        when(eventRepository.findByLotIdOrderBySequenceAsc("12")).thenReturn(List.of());
        when(eventRepository.save(any(TraceEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        TraceEvent event = service.record("12", TraceEventType.WEAVING, "{ \"site\": \"Monastir\" }");

        Instant truncated = Instant.parse("2026-12-01T09:30:00.123Z");
        assertThat(event.getSequence()).isZero();
        assertThat(event.getPreviousHash()).isEqualTo(HashCalculator.GENESIS);
        assertThat(event.getRecordedAt()).isEqualTo(truncated);
        assertThat(event.getPayload()).isEqualTo("{\"site\":\"Monastir\"}");
        assertThat(event.getHash()).isEqualTo(calculator.hash(HashCalculator.GENESIS, "12", TraceEventType.WEAVING,
                "{\"site\":\"Monastir\"}", truncated));
        verify(chainRepository).insertIfAbsent("12", truncated);
        verify(head).advanceTo(event);
    }

    @Test
    void invalidRequestIsRejectedBeforeAnyDatabaseAccess() {
        assertThatThrownBy(() -> service.record("lot 1 ; drop", TraceEventType.DYEING, "{}"))
                .isInstanceOf(InvalidTraceRequestException.class);
        assertThatThrownBy(() -> service.record("12", null, "{}"))
                .isInstanceOf(InvalidTraceRequestException.class);
        assertThatThrownBy(() -> service.record("12", TraceEventType.DYEING, "pas du json"))
                .isInstanceOf(InvalidTraceRequestException.class);

        verifyNoInteractions(chainRepository, eventRepository);
    }

    @Test
    void refusesToAppendToCorruptedChain() {
        Instant at = Instant.parse("2026-12-01T08:00:00Z");
        String genuineHash = calculator.hash(HashCalculator.GENESIS, "12", TraceEventType.WEAVING, "{}", at);
        // Payload modifié après coup : le hachage stocké ne correspond plus
        TraceEvent tampered = new TraceEvent("12", 0, TraceEventType.WEAVING, "{\"x\":1}", at,
                HashCalculator.GENESIS, genuineHash);
        LotChain head = head(0, genuineHash);
        when(chainRepository.findForUpdate("12")).thenReturn(Optional.of(head));
        when(eventRepository.findByLotIdOrderBySequenceAsc("12")).thenReturn(List.of(tampered));

        assertThatThrownBy(() -> service.record("12", TraceEventType.DYEING, "{}"))
                .isInstanceOf(ChainCorruptedException.class)
                .hasMessageContaining("maillon 0");
        verify(eventRepository, never()).save(any());
    }

    @Test
    void historyOfUnknownLotIsNotFound() {
        when(chainRepository.existsById("999")).thenReturn(false);

        assertThatThrownBy(() -> service.history("999", null)).isInstanceOf(LotHistoryNotFoundException.class);
    }

    @Test
    void negativeFromSequenceIsInvalid() {
        assertThatThrownBy(() -> service.history("12", -1L)).isInstanceOf(InvalidTraceRequestException.class);
        verifyNoInteractions(chainRepository, eventRepository);
    }

    @Test
    void verifyOfUnknownLotIsNotFound() {
        when(chainRepository.findById("999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify("999")).isInstanceOf(LotHistoryNotFoundException.class);
    }
}
