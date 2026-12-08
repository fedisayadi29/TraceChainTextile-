package com.tracechain.passport.mapper;

import com.tracechain.passport.dto.ProductResponse;
import com.tracechain.passport.model.Product;
import org.mapstruct.Mapper;

/** Entité Product -> DTO (implémentation générée par MapStruct à la compilation). */
@Mapper
public interface ProductMapper {

    ProductResponse toResponse(Product product);
}
