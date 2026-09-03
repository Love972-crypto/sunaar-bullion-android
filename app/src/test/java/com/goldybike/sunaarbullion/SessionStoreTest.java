package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.json.JSONObject;
import org.junit.Test;

public final class SessionStoreTest {
    @Test
    public void absentSessionIsTheOnlyFreshPairableState() {
        assertNull(SessionStore.decodePersistedSession(null, false));
    }

    @Test
    public void undecryptableOrMalformedStoredSessionFailsClosed() {
        assertThrows(IllegalStateException.class,
                () -> SessionStore.decodePersistedSession(null, true));
        assertThrows(IllegalStateException.class,
                () -> SessionStore.decodePersistedSession("not-json", true));
        assertThrows(IllegalStateException.class,
                () -> SessionStore.decodePersistedSession("{}", true));
    }

    @Test
    public void validExpiredSessionDecodesButIsNotUsable() throws Exception {
        String raw = new JSONObject()
                .put("token", "abcdefghijklmnopqrstuvwxyzABCDEF0123456789")
                .put("vendorId", "vendor_1")
                .put("vendorCode", "vendor_1")
                .put("vendorName", "Lovepreet Chains")
                .put("mobileMasked", "")
                .put("expiresAt", "2020-01-01T00:00:00Z")
                .put("expired", false)
                .toString();

        VendorSession session = SessionStore.decodePersistedSession(raw, true);

        assertEquals("vendor_1", session.vendorId);
        org.junit.Assert.assertFalse(session.isUsable());
    }
}
