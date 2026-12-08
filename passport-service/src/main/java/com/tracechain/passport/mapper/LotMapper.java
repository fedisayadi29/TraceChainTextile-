package com.tracechain.passport.mapper;

import com.tracechain.passport.dto.LotResponse;
import com.tracechain.passport.model.Lot;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Entité Lot -> DTO : le produit n'est exposé que par son identifiant. */
@Mapper
public interface LotMapper {

    @Mapping(target = "productId", source = "product.id")
    LotResponse toResponse(Lot lot);
}
