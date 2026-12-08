package com.tracechain.passport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00.123456789Z");
    private static final ProductRequest REQUEST =
            new ProductRequest("CHM-LIN-099", "Chemise lin", "100% lin");

    @Mock
    private ProductRepository productRepository;
    @Mock
    private LotRepository lotRepository;

    private ProductService service;

    @BeforeEach
    void setUp() {
        service = new ProductService(productRepository, lotRepository, Mappers.getMapper(ProductMapper.class),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createStoresProductWithCreationDate() {
        when(productRepository.existsByReference("CHM-LIN-099")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = service.create(REQUEST);

        ArgumentCaptor<Product> saved = ArgumentCaptor.forClass(Product.class);
        verify(productRepository).save(saved.capture());
        assertThat(saved.getValue().getReference()).isEqualTo("CHM-LIN-099");
        // Précision microseconde, celle de TIMESTAMP WITH TIME ZONE dans PostgreSQL
        assertThat(response.createdAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00.123456Z"));
    }

    @Test
    void duplicateReferenceIsAConflict() {
        when(productRepository.existsByReference("CHM-LIN-099")).thenReturn(true);

        assertThatThrownBy(() -> service.create(REQUEST))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("CHM-LIN-099");
        verify(productRepository, never()).save(any());
    }

    @Test
    void replacingWithAnotherProductsReferenceIsAConflict() {
        Product existing = new Product("OLD-REF-1", "Ancien", "coton", NOW);
        when(productRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(productRepository.existsByReferenceAndIdNot("CHM-LIN-099", 5L)).thenReturn(true);

        assertThatThrownBy(() -> service.replace(5L, REQUEST)).isInstanceOf(ConflictException.class);
        assertThat(existing.getReference()).isEqualTo("OLD-REF-1");
    }

    @Test
    void replaceUpdatesAllFields() {
        Product existing = new Product("OLD-REF-1", "Ancien", "coton", NOW);
        when(productRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(productRepository.existsByReferenceAndIdNot("CHM-LIN-099", 5L)).thenReturn(false);

        ProductResponse response = service.replace(5L, REQUEST);

        assertThat(response.reference()).isEqualTo("CHM-LIN-099");
        assertThat(response.name()).isEqualTo("Chemise lin");
        assertThat(response.composition()).isEqualTo("100% lin");
    }

    @Test
    void unknownProductIsNotFound() {
        when(productRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(404L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(404L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void productWithLotsCannotBeDeleted() {
        Product existing = new Product("TSH-COT-001", "T-shirt", "coton", NOW);
        when(productRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(lotRepository.existsByProductId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("possède des lots");
        verify(productRepository, never()).delete(any());
    }

    @Test
    void productWithoutLotsIsDeleted() {
        Product existing = new Product("TSH-COT-009", "T-shirt", "coton", NOW);
        when(productRepository.findById(9L)).thenReturn(Optional.of(existing));
        when(lotRepository.existsByProductId(9L)).thenReturn(false);

        service.delete(9L);

        verify(productRepository).delete(existing);
    }
}
