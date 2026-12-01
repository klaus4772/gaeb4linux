package com.example.gaebviewer.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class GaebPosition {

    private String number;
    private String originalNumber;
    private String shortText;
    private String longText;
    private boolean hierarchyStage;
    private GaebAreaData areaData;

    private BigDecimal quantity;
    private String unit;

    private BigDecimal unitPrice;
    private final List<GaebTextComplement> bidderTextComplements = new ArrayList<>();

    public String getNumber() {
        return number;
    }

    public String getOriginalNumber() {
        return originalNumber;
    }

    public String getShortText() {
        return shortText;
    }

    public String getLongText() {
        return longText;
    }

    public boolean isHierarchyStage() {
        return hierarchyStage;
    }

    public GaebAreaData getAreaData() {
        return areaData;
    }

    public void setAreaData(GaebAreaData areaData) {
        this.areaData = areaData;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public String getUnit() {
        return unit;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public List<GaebTextComplement> getBidderTextComplements() {
        return bidderTextComplements;
    }

    public void setNumber(String number) {
        this.number = number;
    }

    public void setOriginalNumber(String originalNumber) {
        this.originalNumber = originalNumber;
    }

    public void setShortText(String shortText) {
        this.shortText = shortText;
    }

    public void setLongText(String longText) {
        this.longText = longText;
    }

    public void setHierarchyStage(boolean hierarchyStage) {
        this.hierarchyStage = hierarchyStage;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public void setBidderTextComplements(List<GaebTextComplement> bidderTextComplements) {
        this.bidderTextComplements.clear();
        if (bidderTextComplements != null) {
            this.bidderTextComplements.addAll(bidderTextComplements);
        }
    }

    public BigDecimal getTotalPrice() {
        return GaebPriceCalculator.totalFor(quantity, unitPrice);
    }

    public boolean hasBidderTextComplements() {
        return !bidderTextComplements.isEmpty();
    }

    public boolean hasMissingRequiredBidderTextComplements() {
        return bidderTextComplements.stream().anyMatch(GaebTextComplement::isMissingRequiredValue);
    }
}