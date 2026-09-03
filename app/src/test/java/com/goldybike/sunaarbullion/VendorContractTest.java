package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.List;

public final class VendorContractTest {
    @Test
    public void listRequestUsesNewNoCredentialContract() throws Exception {
        JSONObject request = VendorContract.listRequest();

        assertEquals("LIST_VENDORS", request.getString("kind"));
        assertEquals(AppConstants.APP_VERSION, request.getString("client"));
        assertEquals(2, request.length());
        assertFalse(request.has("pin"));
        assertFalse(request.has("vendorCode"));
    }

    @Test
    public void pairRequestUsesSelectedImmutableIdAndNoPin() throws Exception {
        JSONObject jwk = new JSONObject().put("kty", "EC");
        JSONObject request = VendorContract.pairRequest(
                new VendorOption("vendor_001", "Lovepreet Chains"),
                "dev_abc",
                jwk);

        assertEquals("PAIR_DEVICE", request.getString("kind"));
        assertEquals("vendor_001", request.getString("vendor_id"));
        assertEquals("dev_abc", request.getString("device_id"));
        assertEquals(jwk, request.getJSONObject("public_key_jwk"));
        assertEquals(AppConstants.APP_VERSION, request.getString("client"));
        assertEquals(5, request.length());
        assertFalse(request.has("pin"));
        assertFalse(request.has("vendorCode"));
        assertFalse(request.has("deviceId"));
    }

    @Test
    public void vendorListKeepsActiveValidRowsAndSortsByName() throws Exception {
        JSONObject response = new JSONObject().put("vendors", new JSONArray()
                .put(new JSONObject()
                        .put("vendor_id", "vendor_z")
                        .put("vendor_name", "Zoya Gold")
                        .put("active", true))
                .put(new JSONObject()
                        .put("vendor_id", "vendor_hidden")
                        .put("vendor_name", "Hidden")
                        .put("active", false))
                .put(new JSONObject()
                        .put("vendor_id", "vendor_a")
                        .put("vendor_name", "Ari Jewels"))
                .put(new JSONObject().put("vendor_id", "missing-name")));

        List<VendorOption> result = VendorContract.parseVendors(response);

        assertEquals(2, result.size());
        assertEquals("vendor_a", result.get(0).vendorId);
        assertEquals("Ari Jewels", result.get(0).toString());
        assertEquals("vendor_z", result.get(1).vendorId);
    }

    @Test
    public void vendorListRejectsDuplicateIdsIgnoringCase() throws Exception {
        JSONObject response = new JSONObject().put("vendors", new JSONArray()
                .put(new JSONObject()
                        .put("vendor_id", "VENDOR_1")
                        .put("vendor_name", "First"))
                .put(new JSONObject()
                        .put("vendor_id", "vendor_1")
                        .put("vendor_name", "Second")));

        assertThrows(IllegalArgumentException.class,
                () -> VendorContract.parseVendors(response));
    }

    @Test
    public void vendorListRejectsDuplicateActiveNamesIgnoringCaseAndSpaces() throws Exception {
        JSONObject response = new JSONObject().put("vendors", new JSONArray()
                .put(new JSONObject()
                        .put("vendor_id", "vendor_1")
                        .put("vendor_name", "Love preet Chains")
                        .put("active", true))
                .put(new JSONObject()
                        .put("vendor_id", "vendor_2")
                        .put("vendor_name", "  LOVEPREET   CHAINS ")
                        .put("active", true)));

        assertThrows(IllegalArgumentException.class,
                () -> VendorContract.parseVendors(response));
    }

    @Test
    public void pairResponseStoresSelectedNameAndChecksReturnedId() throws Exception {
        VendorOption selected = new VendorOption("vendor_001", "Lovepreet Chains");
        JSONObject response = new JSONObject()
                .put("token", "abcdefghijklmnopqrstuvwxyzABCDEF0123456789")
                .put("vendor", new JSONObject()
                        .put("vendor_id", "vendor_001")
                        .put("vendor_name", "Lovepreet Chains"))
                .put("expires_at", "2099-01-01T00:00:00Z")
                .put("last_sequence", 18);

        VendorSession session = VendorContract.parsePairResponse(response, selected);

        assertTrue(session.isUsable());
        assertEquals("vendor_001", session.vendorId);
        assertEquals("vendor_001", session.vendorCode);
        assertEquals("Lovepreet Chains", session.vendorName);
        assertEquals(18, VendorContract.lastSequence(response));

        response.getJSONObject("vendor").put("vendor_id", "vendor_999");
        assertThrows(IllegalArgumentException.class,
                () -> VendorContract.parsePairResponse(response, selected));

        response.remove("vendor");
        assertThrows(IllegalArgumentException.class,
                () -> VendorContract.parsePairResponse(response, selected));
    }

    @Test
    public void pairResponseRequiresPresentParseableFutureExpiry() throws Exception {
        VendorOption selected = new VendorOption("vendor_001", "Lovepreet Chains");
        JSONObject response = new JSONObject()
                .put("token", "abcdefghijklmnopqrstuvwxyzABCDEF0123456789")
                .put("vendor_id", "vendor_001")
                .put("vendor_name", "Lovepreet Chains");

        assertThrows(IllegalArgumentException.class,
                () -> VendorContract.parsePairResponse(response, selected));
        response.put("expires_at", "not-an-instant");
        assertThrows(IllegalArgumentException.class,
                () -> VendorContract.parsePairResponse(response, selected));
        response.put("expires_at", "2020-01-01T00:00:00Z");
        assertThrows(IllegalArgumentException.class,
                () -> VendorContract.parsePairResponse(response, selected));
    }
}
