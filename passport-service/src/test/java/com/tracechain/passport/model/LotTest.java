package com.tracechain.passport.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Transitions de statut du lot. */
class LotTest {

    private static Lot newLot() {
        return new Lot("LOT-2026-090", new Product("TSH-COT-001", "T-shirt", "coton", Instant.EPOCH), 10, "TN", Instant.EPOCH);
    }

    @Test
    void shippingMovesAProductionLotToShipped() {
        Lot lot = newLot();

        lot.markShipped();

        assertThat(lot.getStatus()).isEqualTo(LotStatus.SHIPPED);
    }

    @Test
    void shippingDoesNotUndoARecall() {
        Lot lot = newLot();
        lot.recall();

        lot.markShipped();

        assertThat(lot.getStatus()).isEqualTo(LotStatus.RECALLED);
    }

    @Test
    void aLotCanBeRecalledOnlyOnce() {
        Lot lot = newLot();
        lot.markShipped();
        lot.recall();

        assertThat(lot.isRecalled()).isTrue();
        assertThatThrownBy(lot::recall).isInstanceOf(IllegalStateException.class).hasMessageContaining("déjà rappelé");
    }
}
