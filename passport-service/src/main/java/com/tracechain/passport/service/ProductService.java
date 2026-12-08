package com.tracechain.passport.service;

import com.tracechain.passport.dto.ProductRequest;
import com.tracechain.passport.dto.ProductResponse;
import com.tracechain.passport.exception.ConflictException;
import com.tracechain.passport.exception.ResourceNotFoundException;
import com.tracechain.passport.mapper.ProductMapper;
import com.tracechain.passport.model.Product;
import com.tracechain.passport.repository.LotRepository;
import com.tracechain.passport.repository.ProductRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Règles métier du référentiel produits. */
@Service
public class ProductService {

    /** Champs acceptés dans le paramètre sort de GET /products. */
    public static final Set<String> SORTABLE_FIELDS = Set.of("id", "reference", "name", "createdAt");

    private final ProductRepository productRepository;
    private final LotRepository lotRepository;
    private final ProductMapper mapper;
    private final Clock clock;

    public ProductService(ProductRepository productRepository, LotRepository lotRepository,
                          ProductMapper mapper, Clock clock) {
        this.productRepository = productRepository;
        this.lotRepository = lotRepository;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> list(Pageable pageable) {
        return productRepository.findAll(pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        if (productRepository.existsByReference(request.reference())) {
            throw duplicateReference(request.reference());
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        Product saved = productRepository.save(
                new Product(request.reference(), request.name(), request.composition(), now));
        return mapper.toResponse(saved);
    }

    @Transactional
    public ProductResponse replace(Long id, ProductRequest request) {
        Product product = find(id);
        if (productRepository.existsByReferenceAndIdNot(request.reference(), id)) {
            throw duplicateReference(request.reference());
        }
        product.replaceWith(request.reference(), request.name(), request.composition());
        return mapper.toResponse(product);
    }

    /** Un produit qui possède des lots ne peut pas être supprimé (traçabilité). */
    @Transactional
    public void delete(Long id) {
        Product product = find(id);
        if (lotRepository.existsByProductId(id)) {
            throw new ConflictException("le produit " + id + " possède des lots et ne peut pas être supprimé");
        }
        productRepository.delete(product);
    }

    private Product find(Long id) {
        return productRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("produit", id));
    }

    private static ConflictException duplicateReference(String reference) {
        return new ConflictException("la référence produit " + reference + " existe déjà");
    }
}
