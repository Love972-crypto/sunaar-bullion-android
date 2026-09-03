package com.goldybike.sunaarbullion;

public final class LiveProduct {
    public final String productKey;
    public final String scripCode;
    public final String productName;
    public final String latestPrice;
    public final String quotedAt;

    public LiveProduct(
            String productKey,
            String scripCode,
            String productName,
            String latestPrice,
            String quotedAt
    ) {
        this.productKey = productKey;
        this.scripCode = scripCode;
        this.productName = productName;
        this.latestPrice = latestPrice;
        this.quotedAt = quotedAt;
    }

    @Override
    public String toString() {
        return productName;
    }
}
