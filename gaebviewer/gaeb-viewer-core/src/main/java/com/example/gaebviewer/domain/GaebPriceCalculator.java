package com.example.gaebviewer.domain;

import java.math.BigDecimal;
import java.util.List;

public final class GaebPriceCalculator {

    private GaebPriceCalculator() {
    }

    public static BigDecimal totalFor(BigDecimal quantity, BigDecimal unitPrice) {
        if (quantity == null || unitPrice == null) {
            return BigDecimal.ZERO;
        }
        return quantity.multiply(unitPrice);
    }

    public static BigDecimal sum(List<GaebPosition> positions) {
        return positions.stream()
                .map(GaebPosition::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
