package com.tracechain.passport.service;

import com.tracechain.passport.client.compliance.CertificateVerifier;
import com.tracechain.passport.client.trace.TraceClient;
import com.tracechain.passport.client.trace.TraceEventView;
import com.tracechain.passport.dto.OperationRequest;
import com.tracechain.passport.dto.OperationResponse;
import com.tracechain.passport.exception.ConflictException;
import com.tracechain.passport.exception.ResourceNotFoundException;
import com.tracechain.passport.model.CertificateStatus;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.OperationType;
import com.tracechain.passport.repository.LotRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Enregistrement d'une opération de fabrication : vérification SOAP du certificat (résiliente),
 * puis ajout du maillon dans la chaîne du trace-service (gRPC). Les appels distants se font hors
 * transaction ; seule la mise à jour du statut du lot (expédition) est transactionnelle.
 */
@Service
public class OperationService {

    private final LotRepository lotRepository;
    private final CertificateVerifier certificateVerifier;
    private final TraceClient traceClient;
    private final TransactionTemplate transactions;
    private final JsonMapper jsonMapper;

    public OperationService(LotRepository lotRepository, CertificateVerifier certificateVerifier, TraceClient traceClient,
                            TransactionTemplate transactions, JsonMapper jsonMapper) {
        this.lotRepository = lotRepository;
        this.certificateVerifier = certificateVerifier;
        this.traceClient = traceClient;
        this.transactions = transactions;
        this.jsonMapper = jsonMapper;
    }

    public OperationResponse record(Long lotId, OperationRequest request) {
        Lot lot = lotRepository.findById(lotId).orElseThrow(() -> new ResourceNotFoundException("lot", lotId));
        if (lot.isRecalled()) {
            throw new ConflictException("le lot " + lot.getLotCode() + " est rappelé : aucune nouvelle opération n'est acceptée");
        }
        CertificateStatus certificateStatus = request.certificateId() == null
                ? CertificateStatus.NOT_PROVIDED
                : certificateVerifier.verify(request.certificateId());

        TraceEventView event = traceClient.record(lotId, request.type().toChainEvent(), payload(request, certificateStatus));

        if (request.type() == OperationType.SHIPPING) {
            transactions.executeWithoutResult(status -> lotRepository.findById(lotId).ifPresent(Lot::markShipped));
        }
        return new OperationResponse(event.eventId(), lotId, request.type(), request.site(), request.certificateId(),
                certificateStatus, event.timestamp(), event.sequence(), event.hash());
    }

    /** Données métier enregistrées (et hachées) dans le maillon, ordre des champs stable. */
    private String payload(OperationRequest request, CertificateStatus certificateStatus) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("site", request.site());
        if (request.notes() != null) {
            payload.put("notes", request.notes());
        }
        if (request.certificateId() != null) {
            payload.put("certificateId", request.certificateId());
        }
        payload.put("certificateStatus", certificateStatus.name());
        return jsonMapper.writeValueAsString(payload);
    }
}
