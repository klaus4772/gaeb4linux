package com.example.gaebviewer.application.gaeb;

import com.example.gaebviewer.domain.GaebAreaData;

import java.math.BigDecimal;
import java.util.Set;

public final class GaebAreaValidation {
    private static final Set<String> CHANGE_ORDER_STATUSES = Set.of(
            "Recog", "Filed", "Offered", "Withdrawn", "Rejected", "ObjToRecj", "FormAckn", "Approved");

    private GaebAreaValidation() {
    }

    public static void requireValidData(GaebAreaData data) {
        if (data == null || data.changeOrderNumber() < 0 || data.changeOrderNumber() > 999
                || (data.changeOrderNumber() > 0 && (data.changeOrderStatus() == null
                || !CHANGE_ORDER_STATUSES.contains(data.changeOrderStatus())))
                || (data.changeOrderNumber() == 0 && data.changeOrderStatus() != null)) {
            throw new IllegalArgumentException("Ungültige Nachtragsnummer oder Nachtragsstatus.");
        }
        if (data.alternativeGroup() != null) {
            if (data.alternativeGroup() < 0 || data.alternativeGroup() > 999
                    || data.alternativeSerial() == null || data.alternativeSerial() < 0
                    || data.alternativeSerial() > 9 || data.accepted() == null) {
                throw new IllegalArgumentException("Ungültige Angaben zum Alternativbereich.");
            }
        } else if (data.alternativeSerial() != null || data.accepted() != null) {
            throw new IllegalArgumentException("Alternativangaben benötigen eine Grundnummer.");
        }
        if (data.discountPercent() != null && (data.discountPercent().signum() < 0
                || data.discountPercent().compareTo(new BigDecimal("100")) > 0)) {
            throw new IllegalArgumentException("Der Nachlass muss zwischen 0 und 100 Prozent liegen.");
        }
    }
}
