package com.example.gaebviewer.application.editor;

import java.math.BigDecimal;

public record PositionUpdateCommand(
        String oz,
        BigDecimal quantity,
        String unit,
        String shortText,
        String longText,
        BigDecimal unitPrice,
        String textAddition,
        String internalUnit,
        boolean internalUnitProvided,
        String internalServiceNumber,
        boolean internalServiceProvided
) {
    public PositionUpdateCommand(String oz,
                                 BigDecimal quantity,
                                 String unit,
                                 String shortText,
                                 String longText,
                                 BigDecimal unitPrice,
                                 String textAddition,
                                 String internalUnit,
                                 boolean internalUnitProvided) {
        this(oz, quantity, unit, shortText, longText, unitPrice, textAddition,
                internalUnit, internalUnitProvided, null, false);
    }

    public PositionUpdateCommand(String oz,
                                 BigDecimal quantity,
                                 String unit,
                                 String shortText,
                                 String longText,
                                 BigDecimal unitPrice,
                                 String textAddition) {
        this(oz, quantity, unit, shortText, longText, unitPrice, textAddition, null, false, null, false);
    }
}
