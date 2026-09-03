package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class OutboxStore {
    private static final Object LOCK = new Object();
    private static final String OUTBOX_KEY = "signed_event_outbox";
    private static final int MAX_ITEMS = 200;
    private final SecurePreferences preferences;

    public OutboxStore(Context context) {
        preferences = new SecurePreferences(context);
    }

    public void enqueue(SignedEvent event) throws Exception {
        synchronized (LOCK) {
            List<OutboxItem> items = readLocked();
            for (OutboxItem item : items) {
                if (item.eventId().equals(event.eventId())) return;
            }
            if (items.size() >= MAX_ITEMS) throw new IllegalStateException("Secure sync queue is full");
            items.add(new OutboxItem(event.envelope, event.signature, 0, 0, ""));
            writeLocked(items);
        }
    }

    public List<OutboxItem> ordered() {
        synchronized (LOCK) {
            List<OutboxItem> items = readLocked();
            items.sort(Comparator.comparingLong(OutboxItem::sequence)
                    .thenComparing(OutboxItem::eventId));
            return items;
        }
    }

    public int count() {
        synchronized (LOCK) {
            return readLocked().size();
        }
    }

    public String pendingVendorId() {
        synchronized (LOCK) {
            List<OutboxItem> items = readLocked();
            return items.isEmpty() ? "" : items.get(0).vendorId();
        }
    }

    public void remove(String eventId) throws Exception {
        synchronized (LOCK) {
            List<OutboxItem> items = readLocked();
            items.removeIf(item -> item.eventId().equals(eventId));
            writeLocked(items);
        }
    }

    public void replace(OutboxItem replacement) throws Exception {
        synchronized (LOCK) {
            List<OutboxItem> items = readLocked();
            boolean found = false;
            for (int index = 0; index < items.size(); index++) {
                if (items.get(index).eventId().equals(replacement.eventId())) {
                    items.set(index, replacement);
                    found = true;
                    break;
                }
            }
            if (found) writeLocked(items);
        }
    }

    private List<OutboxItem> readLocked() {
        List<OutboxItem> items = new ArrayList<>();
        String raw = preferences.get(OUTBOX_KEY);
        if (raw == null) {
            if (preferences.contains(OUTBOX_KEY)) {
                throw new IllegalStateException("Encrypted outbox cannot be decrypted");
            }
            return items;
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int index = 0; index < array.length(); index++) {
                JSONObject item = array.optJSONObject(index);
                if (item != null) items.add(OutboxItem.fromJson(item));
            }
        } catch (Exception error) {
            throw new IllegalStateException("Encrypted outbox is corrupt", error);
        }
        return items;
    }

    private void writeLocked(List<OutboxItem> items) throws Exception {
        JSONArray array = new JSONArray();
        for (OutboxItem item : items) array.put(item.toJson());
        preferences.put(OUTBOX_KEY, array.toString());
    }
}
