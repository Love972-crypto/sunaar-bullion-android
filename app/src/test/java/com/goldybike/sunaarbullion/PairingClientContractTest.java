package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

public final class PairingClientContractTest {
    @Test public void exposesVendorLockAndRevocationErrorsWithoutRemapping()
            throws Exception {
        IllegalArgumentException locked = PairingClient.collectorError(
                new JSONObject()
                        .put("code", "DEVICE_VENDOR_LOCKED")
                        .put("message", "This device is already linked to another vendor."),
                "Selected vendor pair nahi hua.");
        IllegalArgumentException revoked = PairingClient.collectorError(
                new JSONObject()
                        .put("code", "DEVICE_REVOKED")
                        .put("message", "This device has been revoked."),
                "Selected vendor pair nahi hua.");

        assertEquals(
                "This device is already linked to another vendor. [DEVICE_VENDOR_LOCKED]",
                locked.getMessage());
        assertEquals("This device has been revoked. [DEVICE_REVOKED]",
                revoked.getMessage());
    }

    @Test public void preservesFallbackAndStructuredCodeWhenMessageIsMissing()
            throws Exception {
        IllegalArgumentException error = PairingClient.collectorError(
                new JSONObject().put("error", new JSONObject()
                        .put("code", "PAIRING_STATE_INVALID")),
                "Selected vendor pair nahi hua.");

        assertEquals("Selected vendor pair nahi hua. [PAIRING_STATE_INVALID]",
                error.getMessage());
    }
}
