package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONObject;

final class PendingQuoteStore {
    private static final Object LOCK = new Object();
    private static final String KEY = "pending_quote_submission_v1";
    private final SecurePreferences preferences;

    PendingQuoteStore(Context context) {
        preferences = new SecurePreferences(context);
    }

    PendingQuoteRecord get() {
        synchronized (LOCK) {
            return readLocked();
        }
    }

    void saveIfAbsentOrSame(PendingQuoteRecord record) throws Exception {
        synchronized (LOCK) {
            PendingQuoteRecord current = readLocked();
            if (current != null) {
                if (current.sameSignedSubmission(record.submission)) return;
                throw new IllegalStateException("A different pending quote already exists");
            }
            preferences.put(KEY, record.toJson().toString());
        }
    }

    void requireSame(QuoteSubmission submission) {
        synchronized (LOCK) {
            PendingQuoteRecord current = readLocked();
            if (current == null || !current.sameSignedSubmission(submission)) {
                throw new IllegalStateException("Pending quote proof changed unexpectedly");
            }
        }
    }

    void clearExpected(String eventId) {
        synchronized (LOCK) {
            PendingQuoteRecord current = readLocked();
            if (current == null
                    || !current.submission.signedEvent.eventId().equals(eventId)) {
                throw new IllegalStateException("Pending quote clear target mismatch");
            }
            preferences.remove(KEY);
        }
    }

    private PendingQuoteRecord readLocked() {
        String raw = preferences.get(KEY);
        return decodePersisted(raw, preferences.contains(KEY));
    }

    static PendingQuoteRecord decodePersisted(String raw, boolean storedValueExists) {
        if (raw == null) {
            if (storedValueExists) {
                throw new IllegalStateException("Pending quote cannot be decrypted");
            }
            return null;
        }
        try {
            return PendingQuoteRecord.fromJson(new JSONObject(raw));
        } catch (Exception error) {
            throw new IllegalStateException("Pending quote is corrupt", error);
        }
    }
}
