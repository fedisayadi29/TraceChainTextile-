package com.tracechain.passport.model;

import io.swagger.v3.oas.annotations.media.Schema;

/** Opérations de fabrication déclarables par le fabricant. */
@Schema(enumAsRef = true)
public enum OperationType {
    WEAVING,
    DYEING,
    SEWING,
    QUALITY_CHECK,
    SHIPPING;

    public ChainEventType toChainEvent() {
        return ChainEventType.valueOf(name());
    }
}
