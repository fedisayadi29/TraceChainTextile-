package com.tracechain.passport.service;

import com.tracechain.passport.client.trace.TraceClient;
import com.tracechain.passport.dto.RecallRequest;
import com.tracechain.passport.dto.RecallResponse;
import com.tracechain.passport.exception.ConflictException;
import com.tracechain.passport.exception.ResourceNotFoundException;
import com.tracechain.passport.mapper.RecallMapper;
import com.tracechain.passport.model.ChainEventType;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.Recall;
import com.tracechain.passport.repository.LotRepository;
import com.tracechain.passport.repository.RecallRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Rappel d'un lot : l'événement RECALL est d'abord ajouté à la chaîne (gRPC) ; si le
 * trace-service échoue, rien n'est modifié en base. Ensuite, dans une transaction : création
 * du Recall et passage du lot au statut RECALLED.
 */
@Service
public class RecallService {

    private final LotRepository lotRepository;
    private final RecallRepository recallRepository;
    private final RecallMapper recallMapper;
    private final TraceClient traceClient;
    private final TransactionTemplate transactions;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public RecallService(LotRepository lotRepository, RecallRepository recallRepository, RecallMapper recallMapper,
                         TraceClient traceClient, TransactionTemplate transactions, JsonMapper jsonMapper, Clock clock) {
        this.lotRepository = lotRepository;
        this.recallRepository = recallRepository;
        this.recallMapper = recallMapper;
        this.traceClient = traceClient;
        this.transactions = transactions;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public RecallResponse recall(Long lotId, RecallRequest request) {
        Lot lot = lotRepository.findById(lotId).orElseThrow(() -> new ResourceNotFoundException("lot", lotId));
        if (lot.isRecalled()) {
            throw alreadyRecalled(lot);
        }
        traceClient.record(lotId, ChainEventType.RECALL, jsonMapper.writeValueAsString(Map.of("reason", request.reason())));

        return transactions.execute(status -> {
            Lot managed = lotRepository.findById(lotId).orElseThrow(() -> new ResourceNotFoundException("lot", lotId));
            try {
                managed.recall();
            } catch (IllegalStateException e) {
                // Rappel concurrent validé entre la vérification et cette transaction
                throw alreadyRecalled(managed);
            }
            Recall recall = recallRepository.save(
                    new Recall(managed, request.reason(), clock.instant().truncatedTo(ChronoUnit.MICROS)));
            return recallMapper.toResponse(recall);
        });
    }

    private static ConflictException alreadyRecalled(Lot lot) {
        return new ConflictException("le lot " + lot.getLotCode() + " est déjà rappelé");
    }
}
