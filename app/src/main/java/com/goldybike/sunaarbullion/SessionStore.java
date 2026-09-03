package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONObject;

public final class SessionStore {
    private static final Object SEQUENCE_LOCK = new Object();
    private static final String SESSION_KEY = "device_session";
    private static final String SEQUENCE_KEY = "device_sequence";
    private final SecurePreferences securePreferences;

    public SessionStore(Context context) {
        securePreferences = new SecurePreferences(context);
    }

    public synchronized VendorSession get() {
        String raw = securePreferences.get(SESSION_KEY);
        return decodePersistedSession(raw, securePreferences.contains(SESSION_KEY));
    }

    static VendorSession decodePersistedSession(String raw, boolean storedValueExists) {
        if (raw == null) {
            if (storedValueExists) {
                throw new IllegalStateException("Device session cannot be decrypted");
            }
            return null;
        }
        try {
            return VendorSession.fromJson(new JSONObject(raw));
        } catch (Exception error) {
            throw new IllegalStateException("Device session is corrupt", error);
        }
    }

    public synchronized void save(VendorSession session) throws Exception {
        securePreferences.put(SESSION_KEY, session.toJson().toString());
    }

    public synchronized void markExpired() throws Exception {
        VendorSession current = get();
        if (current == null) return;
        save(new VendorSession(
                current.token, current.vendorId, current.vendorCode, current.vendorName,
                current.mobileMasked, current.expiresAt, true));
    }

    public synchronized void clear() {
        securePreferences.remove(SESSION_KEY);
    }

    public long nextSequence() throws Exception {
        synchronized (SEQUENCE_LOCK) {
            long current = readSequence();
            if (current >= Long.MAX_VALUE - 1) throw new IllegalStateException("Device sequence exhausted");
            long next = current + 1;
            securePreferences.put(SEQUENCE_KEY, Long.toString(next));
            return next;
        }
    }

    public void reconcileSequence(long serverSequence) throws Exception {
        synchronized (SEQUENCE_LOCK) {
            long current = readSequence();
            long reconciled = Math.max(Math.max(serverSequence, 0), current);
            securePreferences.put(SEQUENCE_KEY, Long.toString(reconciled));
        }
    }

    private long readSequence() {
        String raw = securePreferences.get(SEQUENCE_KEY);
        if (raw == null) {
            if (securePreferences.contains(SEQUENCE_KEY)) {
                throw new IllegalStateException("Device sequence cannot be decrypted");
            }
            return 0;
        }
        try {
            long parsed = Long.parseLong(raw);
            if (parsed < 0) throw new NumberFormatException("negative sequence");
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalStateException("Device sequence is corrupt", error);
        }
    }
}
