package com.tracechain.passport.service;

import com.tracechain.passport.dto.LotRequest;
import com.tracechain.passport.dto.LotResponse;
import com.tracechain.passport.exception.BusinessRuleException;
import com.tracechain.passport.exception.ConflictException;
import com.tracechain.passport.exception.ResourceNotFoundException;
import com.tracechain.passport.mapper.LotMapper;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.LotStatus;
import com.tracechain.passport.model.Product;
import com.tracechain.passport.repository.LotRepository;
import com.tracechain.passport.repository.ProductRepository;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Règles métier des lots de production. */
@Service
public class LotService {

    /** Champs acceptés dans le paramètre sort de GET /lots. */
    public static final Set<String> SORTABLE_FIELDS = Set.of("id", "lotCode", "quantity", "status", "createdAt");

    private final LotRepository lotRepository;
    private final ProductRepository productRepository;
    private final LotMapper mapper;
    private final Clock clock;

    public LotService(LotRepository lotRepository, ProductRepository productRepository, LotMapper mapper, Clock clock) {
        this.lotRepository = lotRepository;
        this.productRepository = productRepository;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Liste paginée, éventuellement filtrée par statut. */
    @Transactional(readOnly = true)
    public Page<LotResponse> list(LotStatus status, Pageable pageable) {
        Page<Lot> lots = status == null ? lotRepository.findAll(pageable) : lotRepository.findByStatus(status, pageable);
        return lots.map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public LotResponse get(Long id) {
        return lotRepository.findById(id)
                .map(mapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("lot", id));
    }

    /**
     * Crée un lot IN_PRODUCTION. Produit référencé inexistant : 422 (le corps est bien formé
     * mais viole une règle métier) ; code de lot déjà utilisé : 409.
     */
    @Transactional
    public LotResponse create(LotRequest request) {
        Product product = productRepository.findById(request.productId())
                .orElseThrow(() -> new BusinessRuleException(
                        "le produit " + request.productId() + " n'existe pas : impossible de créer le lot"));
        if (lotRepository.existsByLotCode(request.lotCode())) {
            throw new ConflictException("le code de lot " + request.lotCode() + " existe déjà");
        }
        Lot saved = lotRepository.save(new Lot(request.lotCode(), product, request.quantity(),
                request.originCountry(), clock.instant().truncatedTo(ChronoUnit.MICROS)));
        return mapper.toResponse(saved);
    }
}
