package com.example.gaebviewer.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GaebPriceCalculatorTest {

    @Test
    void sumsPositionTotalsAndTreatsMissingValuesAsZero() {
        GaebPosition priced = new GaebPosition();
        priced.setQuantity(new BigDecimal("2.5"));
        priced.setUnitPrice(new BigDecimal("4.00"));
        GaebPosition withoutPrice = new GaebPosition();
        withoutPrice.setQuantity(new BigDecimal("10"));

        assertThat(GaebPriceCalculator.sum(List.of(priced, withoutPrice)))
                .isEqualByComparingTo("10.00");
    }
}
