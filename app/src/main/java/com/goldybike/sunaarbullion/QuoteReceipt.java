package com.goldybike.sunaarbullion;

public final class QuoteReceipt {
    public final String eventId;
    public final String attemptId;
    public final String productKey;
    public final String productName;
    public final String quantity;
    public final String quantityGrams;
    public final String quantityUnit;
    public final String quotedPrice;
    public final String quotedAt;
    public final String serverTime;
    public final boolean duplicate;
    public final boolean fresh;

    QuoteReceipt(
            String eventId,
            String attemptId,
            String productKey,
            String productName,
            String quantity,
            String quantityGrams,
            String quantityUnit,
            String quotedPrice,
            String quotedAt,
            String serverTime,
            boolean duplicate,
            boolean fresh
    ) {
        this.eventId = eventId;
        this.attemptId = attemptId;
        this.productKey = productKey;
        this.productName = productName;
        this.quantity = quantity;
        this.quantityGrams = quantityGrams;
        this.quantityUnit = quantityUnit;
        this.quotedPrice = quotedPrice;
        this.quotedAt = quotedAt;
        this.serverTime = serverTime;
        this.duplicate = duplicate;
        this.fresh = fresh;
    }
}
