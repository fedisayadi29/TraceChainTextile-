package com.tracechain.trace.service;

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
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Logique métier du journal : ajout sérialisé par lot, lecture et vérification de la chaîne. */
@Service
public class TraceEventService {

    private static final Logger log = LoggerFactory.getLogger(TraceEventService.class);
    private static final Pattern LOT_ID_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private final TraceEventRepository eventRepository;
    private final LotChainRepository chainRepository;
    private final HashCalculator hashCalculator;
    private final ChainVerifier chainVerifier;
    private final PayloadNormalizer payloadNormalizer;
    private final Clock clock;

    public TraceEventService(TraceEventRepository eventRepository, LotChainRepository chainRepository,
                             HashCalculator hashCalculator, ChainVerifier chainVerifier,
                             PayloadNormalizer payloadNormalizer, Clock clock) {
        this.eventRepository = eventRepository;
        this.chainRepository = chainRepository;
        this.hashCalculator = hashCalculator;
        this.chainVerifier = chainVerifier;
        this.payloadNormalizer = payloadNormalizer;
        this.clock = clock;
    }

    /**
     * Ajoute un maillon à la chaîne du lot. Toute la méthode s'exécute dans une transaction
     * qui verrouille la tête de chaîne : deux ajouts simultanés sur le même lot sont
     * sérialisés, alors que des lots différents restent traités en parallèle.
     */
    @Transactional
    public TraceEvent record(String lotId, TraceEventType type, String rawPayload) {
        validateLotId(lotId);
        if (type == null) {
            throw new InvalidTraceRequestException("type d'événement obligatoire");
        }
        String payload = payloadNormalizer.normalize(rawPayload);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);

        chainRepository.insertIfAbsent(lotId, now);
        LotChain head = chainRepository.findForUpdate(lotId)
                .orElseThrow(() -> new IllegalStateException("tête de chaîne absente après création : " + lotId));

        // On ne chaîne jamais un nouveau maillon sur une chaîne falsifiée
        List<TraceEvent> existing = eventRepository.findByLotIdOrderBySequenceAsc(lotId);
        ChainVerification verification = chainVerifier.verify(existing, head.getLastSequence());
        if (!verification.valid() || !head.getLastHash().equals(lastHashOf(existing))) {
            ChainVerification failure = verification.valid()
                    ? ChainVerification.corrupted(existing.size(), existing.size(), "tête de chaîne incohérente")
                    : verification;
            throw new ChainCorruptedException(lotId, failure);
        }

        long sequence = head.getLastSequence() + 1;
        String hash = hashCalculator.hash(head.getLastHash(), lotId, type, payload, now);
        TraceEvent event = eventRepository.save(
                new TraceEvent(lotId, sequence, type, payload, now, head.getLastHash(), hash));
        head.advanceTo(event);
        log.info("Maillon ajouté : lot={} sequence={} type={} hash={}", lotId, sequence, type, hash);
        return event;
    }

    /** Historique du lot dans l'ordre de la chaîne, éventuellement à partir d'une séquence. */
    @Transactional(readOnly = true)
    public List<TraceEvent> history(String lotId, Long fromSequence) {
        validateLotId(lotId);
        if (fromSequence != null && fromSequence < 0) {
            throw new InvalidTraceRequestException("from_sequence doit être positif ou nul");
        }
        if (!chainRepository.existsById(lotId)) {
            throw new LotHistoryNotFoundException(lotId);
        }
        return fromSequence == null
                ? eventRepository.findByLotIdOrderBySequenceAsc(lotId)
                : eventRepository.findByLotIdAndSequenceGreaterThanEqualOrderBySequenceAsc(lotId, fromSequence);
    }

    /** Recalcule toute la chaîne du lot. */
    @Transactional(readOnly = true)
    public ChainVerification verify(String lotId) {
        validateLotId(lotId);
        LotChain head = chainRepository.findById(lotId)
                .orElseThrow(() -> new LotHistoryNotFoundException(lotId));
        ChainVerification verification = chainVerifier.verify(
                eventRepository.findByLotIdOrderBySequenceAsc(lotId), head.getLastSequence());
        if (!verification.valid()) {
            log.warn("Chaîne corrompue : lot={} maillon={} raison={}", lotId,
                    verification.firstCorruptedIndex().orElse(-1), verification.reason());
        }
        return verification;
    }

    private static String lastHashOf(List<TraceEvent> events) {
        return events.isEmpty() ? HashCalculator.GENESIS : events.getLast().getHash();
    }

    private static void validateLotId(String lotId) {
        if (lotId == null || !LOT_ID_PATTERN.matcher(lotId).matches()) {
            throw new InvalidTraceRequestException(
                    "lot_id obligatoire : 1 à 64 caractères parmi lettres, chiffres, '.', '_' et '-'");
        }
    }
}
