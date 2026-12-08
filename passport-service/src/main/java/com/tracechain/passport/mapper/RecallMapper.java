package com.tracechain.passport.mapper;

import com.tracechain.passport.dto.RecallResponse;
import com.tracechain.passport.model.Recall;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Entité Recall -> DTO : le lot n'est exposé que par son identifiant. */
@Mapper
public interface RecallMapper {

    @Mapping(target = "lotId", source = "lot.id")
    RecallResponse toResponse(Recall recall);
}
