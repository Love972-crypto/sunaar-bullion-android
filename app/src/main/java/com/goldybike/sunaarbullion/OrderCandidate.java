package com.goldybike.sunaarbullion;

public final class OrderCandidate {
    public final String source;
    public final String orderId;
    public final String symbol;
    public final String side;
    public final String quantity;
    public final String price;
    public final String status;
    public final String confidence;
    public final String rowFingerprint;
    public final int ledgerIndex;
    public final String pagePath;
    public final String observedAt;

    public OrderCandidate(
            String source,
            String orderId,
            String symbol,
            String side,
            String quantity,
            String price,
            String status,
            String confidence,
            String rowFingerprint,
            int ledgerIndex,
            String pagePath,
            String observedAt
    ) {
        this.source = source;
        this.orderId = orderId;
        this.symbol = symbol;
        this.side = side;
        this.quantity = quantity;
        this.price = price;
        this.status = status;
        this.confidence = confidence;
        this.rowFingerprint = rowFingerprint;
        this.ledgerIndex = ledgerIndex;
        this.pagePath = pagePath;
        this.observedAt = observedAt;
    }
}
