package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;

public final class RejectedEventStore {
    private static final Object LOCK = new Object();
    private static final String KEY = "rejected_signed_events";
    private static final int MAX_ITEMS = 100;
    private final SecurePreferences preferences;

    public RejectedEventStore(Context context) {
        preferences = new SecurePreferences(context);
    }

    public void add(OutboxItem item, int httpStatus, JSONObject response, String reason) throws Exception {
        synchronized (LOCK) {
            JSONArray items = readLocked();
            JSONObject rejected = new JSONObject()
                    .put("eventId", item.eventId())
                    .put("vendorId", item.vendorId())
                    .put("sequence", item.sequence())
                    .put("source", item.envelope.optString("source"))
                    .put("envelope", item.envelope)
                    .put("signature", item.signature)
                    .put("httpStatus", httpStatus)
                    .put("code", TextNormalizer.clean(response == null ? "" : response.optString("code"), 80))
                    .put("message", TextNormalizer.clean(response == null ? reason : response.optString("message", reason), 180))
                    .put("rejectedAt", Instant.now().toString());
            JSONArray next = new JSONArray().put(rejected);
            for (int index = 0; index < items.length() && next.length() < MAX_ITEMS; index++) {
                JSONObject existing = items.optJSONObject(index);
                if (existing != null && !item.eventId().equals(existing.optString("eventId"))) next.put(existing);
            }
            preferences.put(KEY, next.toString());
        }
    }

    public int count() {
        synchronized (LOCK) {
            return readLocked().length();
        }
    }

    private JSONArray readLocked() {
        String raw = preferences.get(KEY);
        if (raw == null) {
            if (preferences.contains(KEY)) throw new IllegalStateException("Rejected event store cannot be decrypted");
            return new JSONArray();
        }
        try {
            return new JSONArray(raw);
        } catch (Exception error) {
            throw new IllegalStateException("Rejected event store is corrupt", error);
        }
    }
}
