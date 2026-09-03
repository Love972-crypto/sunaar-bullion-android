package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.regex.Pattern;

public final class EventFactory {
    private static final Pattern ATTEMPT_ID = Pattern.compile("^att_[A-Za-z0-9_-]{8,80}$");
    private final SecureIdentity identity;
    private final SessionStore sessionStore;

    public EventFactory(Context context) {
        identity = new SecureIdentity(context);
        sessionStore = new SessionStore(context);
    }

    public SignedEvent create(PurchaseIntent intent, OrderCandidate candidate) throws Exception {
        VendorSession session = sessionStore.get();
        if (session == null || !session.isUsable()) throw new SecurityException("Vendor session expired");
        long sequence = sessionStore.nextSequence();
        String rawEventId = String.join("|",
                session.vendorId,
                candidate.orderId == null ? intent.id : candidate.orderId,
                candidate.rowFingerprint,
                intent.attemptedAt);
        String eventId = "evt_" + Base64Url.encode(MessageDigest.getInstance("SHA-256")
                .digest(rawEventId.getBytes(StandardCharsets.UTF_8))).substring(0, 36);

        JSONObject trade = new JSONObject()
                .put("orderId", candidate.orderId == null ? JSONObject.NULL : candidate.orderId)
                .put("symbol", TextNormalizer.clean(candidate.symbol, 80))
                .put("side", "BUY")
                .put("price", candidate.price)
                .put("status", candidate.status)
                .put("confidence", AppConstants.SOURCE_MARKET.equals(candidate.source) ? "LOW" : candidate.confidence)
                .put("mode", intent.mode);
        GramQuantity.addObservedFields(trade, candidate.quantity);
        JSONObject envelope = new JSONObject()
                .put("schemaVersion", 1)
                .put("eventId", eventId)
                .put("deviceId", identity.deviceId())
                .put("vendorId", session.vendorId)
                .put("vendorCode", session.vendorCode)
                .put("sequence", sequence)
                .put("source", candidate.source)
                .put("capturedAt", candidate.observedAt)
                .put("attemptedAt", intent.attemptedAt)
                .put("parserVersion", AppConstants.PARSER_VERSION)
                .put("extensionVersion", AppConstants.APP_VERSION)
                .put("pagePath", candidate.pagePath)
                .put("trade", trade);
        return new SignedEvent(envelope, identity.sign(envelope));
    }

    public SignedEvent createAttempt(
            PurchaseIntent intent,
            String status,
            String errorMessage,
            long capturedAtMs
    ) throws Exception {
        JSONObject attempt = attemptPayload(intent, status, errorMessage);
        VendorSession session = sessionStore.get();
        if (session == null || !session.isUsable()) throw new SecurityException("Vendor session expired");
        long sequence = sessionStore.nextSequence();
        String rawEventId = String.join("|",
                session.vendorId,
                intent.id,
                status,
                attempt.optString("errorMessage"));
        String eventId = "evt_" + Base64Url.encode(MessageDigest.getInstance("SHA-256")
                .digest(rawEventId.getBytes(StandardCharsets.UTF_8))).substring(0, 36);
        JSONObject envelope = attemptEnvelope(
                intent,
                attempt,
                eventId,
                identity.deviceId(),
                session.vendorId,
                session.vendorCode,
                sequence,
                capturedAtMs);
        return new SignedEvent(envelope, identity.sign(envelope));
    }

    static JSONObject attemptEnvelope(
            PurchaseIntent intent,
            JSONObject attempt,
            String eventId,
            String deviceId,
            String vendorId,
            String vendorCode,
            long sequence,
            long capturedAtMs
    ) throws Exception {
        return new JSONObject()
                .put("schemaVersion", 1)
                .put("eventId", eventId)
                .put("deviceId", deviceId)
                .put("vendorId", vendorId)
                .put("vendorCode", vendorCode)
                .put("sequence", sequence)
                .put("source", AppConstants.SOURCE_BUY_ATTEMPT)
                .put("capturedAt", Instant.ofEpochMilli(capturedAtMs).toString())
                .put("attemptedAt", intent.attemptedAt)
                .put("parserVersion", AppConstants.PARSER_VERSION)
                .put("extensionVersion", AppConstants.APP_VERSION)
                .put("pagePath", ArihantUrls.BUY_PATH)
                .put("attempt", attempt);
    }

    static JSONObject attemptPayload(
            PurchaseIntent intent,
            String status,
            String errorMessage
    ) throws Exception {
        if (intent == null || !ATTEMPT_ID.matcher(intent.id).matches()) {
            throw new IllegalArgumentException("Invalid attempt ID");
        }
        if (!AppConstants.MODE_PENDING.equals(intent.mode)
                && !AppConstants.MODE_MARKET.equals(intent.mode)) {
            throw new IllegalArgumentException("Invalid BUY mode");
        }
        if (!intent.quotedPrice.isEmpty() && !TextNormalizer.isPositiveDecimalAtMost(
                intent.quotedPrice, AppConstants.MAX_ATTEMPT_QUOTED_PRICE)) {
            throw new IllegalArgumentException("Invalid quoted price");
        }
        String symbol = TextNormalizer.clean(intent.symbol, 80);
        String scripCode = TextNormalizer.clean(intent.scripCode, 40);
        String sanitizedError = ArihantAlertSanitizer.sanitize(errorMessage);
        if (AppConstants.ATTEMPT_STATUS_ATTEMPTED.equals(status)) {
            sanitizedError = "";
        } else if (AppConstants.ATTEMPT_STATUS_ERROR.equals(status)) {
            if (sanitizedError.isEmpty()) throw new IllegalArgumentException("ERROR requires a message");
        } else {
            throw new IllegalArgumentException("Invalid attempt status");
        }
        JSONObject payload = new JSONObject()
                .put("attemptId", intent.id)
                .put("symbol", symbol)
                .put("scripCode", scripCode)
                .put("side", "BUY")
                .put("quotedPrice", TextNormalizer.decimal(intent.quotedPrice))
                .put("mode", intent.mode)
                .put("status", status)
                .put("errorMessage", sanitizedError);
        GramQuantity.addObservedFields(payload, intent.quantity);
        return payload;
    }
}
