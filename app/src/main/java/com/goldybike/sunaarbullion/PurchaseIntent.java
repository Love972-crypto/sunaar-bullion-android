package com.goldybike.sunaarbullion;

public final class PurchaseIntent {
    public final String id;
    public final String clientNonce;
    public final String mode;
    public final String symbol;
    public final String scripCode;
    public final String quantity;
    public final String quotedPrice;
    public final long attemptedAtMs;
    public final String attemptedAt;
    public final long expiresAtMs;
    public String successConfirmedAt;
    public long successConfirmedAtMs;
    public boolean attemptReported;
    public String errorMessage = "";
    public long errorCapturedAtMs;
    public boolean restoredAfterProcessDeath;

    public PurchaseIntent(
            String id,
            String clientNonce,
            String mode,
            String symbol,
            String scripCode,
            String quantity,
            String quotedPrice,
            long attemptedAtMs,
            String attemptedAt,
            long expiresAtMs
    ) {
        this.id = id;
        this.clientNonce = clientNonce;
        this.mode = mode;
        this.symbol = symbol;
        this.scripCode = scripCode;
        this.quantity = quantity;
        this.quotedPrice = quotedPrice;
        this.attemptedAtMs = attemptedAtMs;
        this.attemptedAt = attemptedAt;
        this.expiresAtMs = expiresAtMs;
    }
}
