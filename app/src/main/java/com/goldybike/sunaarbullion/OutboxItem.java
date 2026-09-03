package com.goldybike.sunaarbullion;

import org.json.JSONException;
import org.json.JSONObject;

public final class OutboxItem {
    public final JSONObject envelope;
    public final String signature;
    public final int attemptCount;
    public final long nextAttemptAt;
    public final String lastError;

    public OutboxItem(
            JSONObject envelope,
            String signature,
            int attemptCount,
            long nextAttemptAt,
            String lastError
    ) {
        this.envelope = envelope;
        this.signature = signature;
        this.attemptCount = attemptCount;
        this.nextAttemptAt = nextAttemptAt;
        this.lastError = lastError;
    }

    public String eventId() {
        return envelope.optString("eventId");
    }

    public long sequence() {
        return envelope.optLong("sequence", -1);
    }

    public String vendorId() {
        return envelope.optString("vendorId");
    }

    public JSONObject requestBody() throws JSONException {
        return new JSONObject(envelope.toString()).put("signature", signature);
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject()
                .put("envelope", envelope)
                .put("signature", signature)
                .put("attemptCount", attemptCount)
                .put("nextAttemptAt", nextAttemptAt)
                .put("lastError", lastError);
    }

    public OutboxItem retry(String error, long nowMs) {
        int attempts = Math.min(attemptCount + 1, 30);
        long exponent = Math.min(attempts - 1, 10);
        long delay = Math.min(6L * 60L * 60L * 1000L, 30_000L * (1L << exponent));
        return new OutboxItem(envelope, signature, attempts, nowMs + delay,
                TextNormalizer.clean(error, 180));
    }

    public static OutboxItem fromJson(JSONObject json) {
        JSONObject envelope = json.optJSONObject("envelope");
        if (envelope == null) throw new IllegalArgumentException("Missing envelope");
        return new OutboxItem(
                envelope,
                json.optString("signature"),
                Math.max(0, json.optInt("attemptCount", 0)),
                Math.max(0, json.optLong("nextAttemptAt", 0)),
                TextNormalizer.clean(json.optString("lastError"), 180)
        );
    }
}
