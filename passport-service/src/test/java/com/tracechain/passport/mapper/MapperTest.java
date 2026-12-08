package com.tracechain.passport.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.tracechain.passport.dto.LotResponse;
import com.tracechain.passport.dto.ProductResponse;
import com.tracechain.passport.model.Lot;
import com.tracechain.passport.model.LotStatus;
import com.tracechain.passport.model.Product;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.test.util.ReflectionTestUtils;

/** Vérifie les mappers générés par MapStruct (aucune entité JPA n'est exposée telle quelle). */
class MapperTest {

    private static final Instant CREATED = Instant.parse("2026-11-02T08:00:00Z");

    private final ProductMapper productMapper = Mappers.getMapper(ProductMapper.class);
    private final LotMapper lotMapper = Mappers.getMapper(LotMapper.class);

    private static Product product(long id) {
        Product product = new Product("TSH-COT-001", "T-shirt coton biologique", "100% coton biologique", CREATED);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    @Test
    void productIsMappedFieldByField() {
        ProductResponse response = productMapper.toResponse(product(7L));

        assertThat(response).isEqualTo(new ProductResponse(7L, "TSH-COT-001", "T-shirt coton biologique",
                "100% coton biologique", CREATED));
    }

    @Test
    void lotExposesOnlyTheProductIdentifier() {
        Lot lot = new Lot("LOT-2026-010", product(3L), 450, "TN", CREATED);
        ReflectionTestUtils.setField(lot, "id", 12L);

        LotResponse response = lotMapper.toResponse(lot);

        assertThat(response).isEqualTo(new LotResponse(12L, "LOT-2026-010", 3L, 450, "TN",
                LotStatus.IN_PRODUCTION, CREATED));
    }
}
