package com.goldybike.sunaarbullion;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;

public final class VendorSession {
    public final String token;
    public final String vendorId;
    public final String vendorCode;
    public final String vendorName;
    public final String mobileMasked;
    public final String expiresAt;
    public final boolean expired;

    public VendorSession(
            String token,
            String vendorId,
            String vendorCode,
            String vendorName,
            String mobileMasked,
            String expiresAt,
            boolean expired
    ) {
        this.token = token;
        this.vendorId = vendorId;
        this.vendorCode = vendorCode;
        this.vendorName = vendorName;
        this.mobileMasked = mobileMasked;
        this.expiresAt = expiresAt;
        this.expired = expired;
    }

    public boolean isUsable() {
        if (expired
                || !token.matches("[A-Za-z0-9_-]{32,256}")
                || vendorId.isEmpty()
                || vendorName.isEmpty()
                || expiresAt.isEmpty()) return false;
        try {
            return Instant.parse(expiresAt).isAfter(Instant.now());
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject()
                .put("token", token)
                .put("vendorId", vendorId)
                .put("vendorCode", vendorCode)
                .put("vendorName", vendorName)
                .put("mobileMasked", mobileMasked)
                .put("expiresAt", expiresAt)
                .put("expired", expired);
    }

    public static VendorSession fromJson(JSONObject json) {
        String token = json.optString("token");
        String vendorId = TextNormalizer.clean(json.optString("vendorId"), 80);
        String vendorCode = TextNormalizer.clean(json.optString("vendorCode"), 80);
        String vendorName = TextNormalizer.clean(json.optString("vendorName"), 100);
        String expiresAt = TextNormalizer.clean(json.optString("expiresAt"), 60);
        if (!token.matches("[A-Za-z0-9_-]{32,256}")
                || vendorId.isEmpty()
                || vendorName.isEmpty()
                || expiresAt.isEmpty()) {
            throw new IllegalArgumentException("Persisted device session is invalid");
        }
        try {
            Instant.parse(expiresAt);
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Persisted device session expiry is invalid", error);
        }
        if (vendorCode.isEmpty()) vendorCode = vendorId;
        return new VendorSession(
                token,
                vendorId,
                vendorCode,
                vendorName,
                json.optString("mobileMasked"),
                expiresAt,
                json.optBoolean("expired", false)
        );
    }
}
