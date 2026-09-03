package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONObject;

public final class VerificationStateStore implements VerificationPolicy.Persistence {
    private static final String KEY = "short_lived_verification_state";
    private final SecurePreferences preferences;
    private final SessionStore sessions;
    private final SecureIdentity identity;

    public VerificationStateStore(Context context) {
        preferences = new SecurePreferences(context);
        sessions = new SessionStore(context);
        identity = new SecureIdentity(context);
    }

    @Override
    public PurchaseIntent load() {
        String raw = preferences.get(KEY);
        if (raw == null) {
            if (preferences.contains(KEY)) throw new IllegalStateException("Verification state cannot be decrypted");
            return null;
        }
        try {
            JSONObject json = new JSONObject(raw);
            VendorSession session = sessions.get();
            if (session == null || !session.isUsable()
                    || !session.vendorId.equals(json.optString("vendorId"))
                    || !identity.deviceId().equals(json.optString("deviceId"))) {
                clear();
                return null;
            }
            PurchaseIntent intent = new PurchaseIntent(
                    json.optString("id"),
                    json.optString("clientNonce"),
                    json.optString("mode"),
                    json.optString("symbol"),
                    json.optString("scripCode"),
                    json.optString("quantity"),
                    json.optString("quotedPrice"),
                    json.optLong("attemptedAtMs"),
                    json.optString("attemptedAt"),
                    json.optLong("expiresAtMs")
            );
            intent.successConfirmedAt = json.optString("successConfirmedAt");
            intent.successConfirmedAtMs = json.optLong("successConfirmedAtMs");
            intent.attemptReported = json.optBoolean("attemptReported");
            intent.errorMessage = json.optString("errorMessage");
            intent.errorCapturedAtMs = json.optLong("errorCapturedAtMs");
            return intent;
        } catch (Exception error) {
            throw new IllegalStateException("Verification state is invalid", error);
        }
    }

    @Override
    public void save(PurchaseIntent intent) {
        try {
            VendorSession session = sessions.get();
            if (session == null || !session.isUsable()) throw new SecurityException("Vendor session unavailable");
            JSONObject json = new JSONObject()
                    .put("vendorId", session.vendorId)
                    .put("deviceId", identity.deviceId())
                    .put("id", intent.id)
                    .put("clientNonce", intent.clientNonce)
                    .put("mode", intent.mode)
                    .put("symbol", intent.symbol)
                    .put("scripCode", intent.scripCode)
                    .put("quantity", intent.quantity)
                    .put("quotedPrice", intent.quotedPrice)
                    .put("attemptedAtMs", intent.attemptedAtMs)
                    .put("attemptedAt", intent.attemptedAt)
                    .put("expiresAtMs", intent.expiresAtMs)
                    .put("successConfirmedAt", intent.successConfirmedAt == null ? "" : intent.successConfirmedAt)
                    .put("successConfirmedAtMs", intent.successConfirmedAtMs)
                    .put("attemptReported", intent.attemptReported)
                    .put("errorMessage", intent.errorMessage == null ? "" : intent.errorMessage)
                    .put("errorCapturedAtMs", intent.errorCapturedAtMs);
            preferences.put(KEY, json.toString());
        } catch (Exception error) {
            throw new IllegalStateException("Verification state could not be saved", error);
        }
    }

    @Override
    public void clear() {
        preferences.remove(KEY);
    }
}
