package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;

public final class QuoteEventFactory {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final SecureIdentity identity;
    private final SessionStore sessionStore;

    public QuoteEventFactory(Context context) {
        identity = new SecureIdentity(context);
        sessionStore = new SessionStore(context);
    }

    public QuoteSubmission create(
            String productKey,
            String scripCode,
            String quantity,
            long capturedAtMs
    )
            throws Exception {
        VendorSession session = sessionStore.get();
        if (session == null || !session.isUsable()) {
            throw new SecurityException("Vendor session expired hai.");
        }
        JSONObject attempt = attemptPayload(newAttemptId(), productKey, scripCode, quantity);
        long sequence = sessionStore.nextSequence();
        String deviceId = identity.deviceId();
        String eventId = eventId(
                session.vendorId,
                attempt.getString("attemptId"),
                deviceId);
        JSONObject envelope = envelope(
                attempt,
                eventId,
                deviceId,
                session.vendorId,
                session.vendorCode,
                sequence,
                capturedAtMs);
        return new QuoteSubmission(
                new SignedEvent(envelope, identity.sign(envelope)),
                attempt.getString("attemptId"),
                attempt.getString("productKey"),
                attempt.getString("scripCode"),
                attempt.getString("quantity"),
                attempt.getString("quantityGrams"),
                attempt.getString("quantityUnit"));
    }

    static JSONObject attemptPayload(
            String attemptId,
            String productKey,
            String scripCode,
            String quantity
    )
            throws Exception {
        String key = productKey == null ? "" : productKey;
        String scrip = scripCode == null ? "" : scripCode;
        String normalizedQuantity = GramQuantity.normalizeWhole(quantity);
        if (!attemptId.matches("att_[A-Za-z0-9_-]{8,80}")) {
            throw new IllegalArgumentException("Invalid quote attempt ID");
        }
        if (!ProductIdentity.isValid(key, scrip)) {
            throw new IllegalArgumentException("Product select karein.");
        }
        if (normalizedQuantity.isEmpty()) {
            throw new IllegalArgumentException(
                    "Quantity (GM) whole number 1-1000000 bharein.");
        }
        return new JSONObject()
                .put("attemptId", attemptId)
                .put("status", AppConstants.QUOTE_STATUS_SUBMITTED)
                .put("mode", AppConstants.MODE_INTENT)
                .put("side", "BUY")
                .put("productKey", key)
                .put("scripCode", scrip)
                .put("quantity", normalizedQuantity)
                .put("quantityGrams", normalizedQuantity)
                .put("quantityUnit", GramQuantity.UNIT);
    }

    static JSONObject envelope(
            JSONObject attempt,
            String eventId,
            String deviceId,
            String vendorId,
            String vendorCode,
            long sequence,
            long capturedAtMs
    ) throws Exception {
        String capturedAt = Instant.ofEpochMilli(capturedAtMs).toString();
        return new JSONObject()
                .put("schemaVersion", 1)
                .put("eventId", eventId)
                .put("deviceId", deviceId)
                .put("vendorId", vendorId)
                .put("vendorCode", vendorCode)
                .put("sequence", sequence)
                .put("source", AppConstants.SOURCE_QUOTE)
                .put("capturedAt", capturedAt)
                .put("attemptedAt", capturedAt)
                .put("parserVersion", AppConstants.PARSER_VERSION)
                .put("extensionVersion", AppConstants.APP_VERSION)
                .put("pagePath", AppConstants.NATIVE_INTENT_PATH)
                .put("attempt", attempt);
    }

    private static String newAttemptId() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return "att_" + Base64Url.encode(bytes);
    }

    private static String eventId(String vendorId, String attemptId, String deviceId)
            throws Exception {
        String raw = String.join("|", vendorId, attemptId, deviceId);
        return "evt_" + Base64Url.encode(MessageDigest.getInstance("SHA-256")
                .digest(raw.getBytes(StandardCharsets.UTF_8))).substring(0, 36);
    }
}
