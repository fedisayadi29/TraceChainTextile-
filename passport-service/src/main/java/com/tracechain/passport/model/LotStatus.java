package com.tracechain.passport.model;

import io.swagger.v3.oas.annotations.media.Schema;

/** Cycle de vie d'un lot : en production, expédié, rappelé. */
@Schema(enumAsRef = true)
public enum LotStatus {
    IN_PRODUCTION,
    SHIPPED,
    RECALLED
}
