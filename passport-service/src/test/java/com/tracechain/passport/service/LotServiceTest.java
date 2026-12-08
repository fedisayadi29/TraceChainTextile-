package com.tracechain.passport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

@ExtendWith(MockitoExtension.class)
class LotServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final LotRequest REQUEST = new LotRequest("LOT-2026-050", 3L, 250, "TN");

    @Mock
    private LotRepository lotRepository;
    @Mock
    private ProductRepository productRepository;

    private LotService service;

    @BeforeEach
    void setUp() {
        service = new LotService(lotRepository, productRepository, Mappers.getMapper(LotMapper.class),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Product product(long id) {
        Product product = new Product("JEA-DEN-002", "Jean", "coton", NOW);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    @Test
    void newLotStartsInProduction() {
        when(productRepository.findById(3L)).thenReturn(Optional.of(product(3L)));
        when(lotRepository.existsByLotCode("LOT-2026-050")).thenReturn(false);
        when(lotRepository.save(any(Lot.class))).thenAnswer(inv -> inv.getArgument(0));

        LotResponse response = service.create(REQUEST);

        assertThat(response.status()).isEqualTo(LotStatus.IN_PRODUCTION);
        assertThat(response.productId()).isEqualTo(3L);
        assertThat(response.quantity()).isEqualTo(250);
        assertThat(response.createdAt()).isEqualTo(NOW);
    }

    @Test
    void missingProductBreaksABusinessRule() {
        when(productRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(REQUEST))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("produit 3");
        verify(lotRepository, never()).save(any());
    }

    @Test
    void duplicateLotCodeIsAConflict() {
        when(productRepository.findById(3L)).thenReturn(Optional.of(product(3L)));
        when(lotRepository.existsByLotCode("LOT-2026-050")).thenReturn(true);

        assertThatThrownBy(() -> service.create(REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("LOT-2026-050");
        verify(lotRepository, never()).save(any());
    }

    @Test
    void unknownLotIsNotFound() {
        when(lotRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
