package com.example.gaebviewer.domain;

import java.math.BigDecimal;

public record GaebAreaData(int changeOrderNumber, String changeOrderStatus,
                           Integer alternativeGroup, Integer alternativeSerial, Boolean accepted,
                           BigDecimal discountPercent) {
}
