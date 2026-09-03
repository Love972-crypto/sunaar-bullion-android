package com.goldybike.sunaarbullion;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

final class VendorContract {
    private static final int MAX_VENDORS = 1_000;

    private VendorContract() {}

    static JSONObject listRequest() throws Exception {
        return new JSONObject()
                .put("kind", "LIST_VENDORS")
                .put("client", AppConstants.APP_VERSION);
    }

    static JSONObject pairRequest(
            VendorOption vendor,
            String deviceId,
            JSONObject publicKeyJwk
    ) throws Exception {
        return new JSONObject()
                .put("kind", "PAIR_DEVICE")
                .put("vendor_id", vendor.vendorId)
                .put("device_id", deviceId)
                .put("public_key_jwk", publicKeyJwk)
                .put("client", AppConstants.APP_VERSION);
    }

    static List<VendorOption> parseVendors(JSONObject response) {
        JSONArray vendors = response.optJSONArray("vendors");
        if (vendors == null) {
            JSONObject data = response.optJSONObject("data");
            if (data != null) vendors = data.optJSONArray("vendors");
        }
        if (vendors == null || vendors.length() > MAX_VENDORS) {
            throw new IllegalArgumentException("Vendor list verify nahi hui.");
        }

        Map<String, VendorOption> unique = new LinkedHashMap<>();
        Set<String> uniqueNames = new HashSet<>();
        for (int index = 0; index < vendors.length(); index++) {
            JSONObject item = vendors.optJSONObject(index);
            if (item == null || (item.has("active") && !item.optBoolean("active", false))) continue;
            String id = TextNormalizer.clean(item.optString("vendor_id"), 80);
            String name = TextNormalizer.clean(item.optString("vendor_name"), 100);
            if (id.isEmpty() || name.isEmpty()) continue;
            String key = id.toLowerCase(Locale.ROOT);
            if (unique.containsKey(key)) {
                throw new IllegalArgumentException("Vendor list me duplicate ID hai.");
            }
            String nameKey = name.toLowerCase(Locale.ROOT).replace(" ", "");
            if (!uniqueNames.add(nameKey)) {
                throw new IllegalArgumentException("Vendor list me duplicate active name hai.");
            }
            unique.put(key, new VendorOption(id, name));
        }
        if (unique.isEmpty()) throw new IllegalArgumentException("Koi active vendor nahi mila.");

        List<VendorOption> result = new ArrayList<>(unique.values());
        result.sort(Comparator.comparing(
                option -> option.vendorName,
                String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(result);
    }

    static VendorSession parsePairResponse(JSONObject response, VendorOption selected) {
        String token = response.optString("token");
        JSONObject vendor = response.optJSONObject("vendor");
        String returnedId = vendor == null ? response.optString("vendor_id")
                : vendor.optString("vendor_id", vendor.optString("id"));
        String returnedName = vendor == null ? response.optString("vendor_name")
                : vendor.optString("vendor_name", vendor.optString("name"));
        returnedId = TextNormalizer.clean(returnedId, 80);
        returnedName = TextNormalizer.clean(returnedName, 100);
        if (returnedName.isEmpty()) returnedName = selected.vendorName;

        if (!token.matches("[A-Za-z0-9_-]{32,256}")
                || returnedId.isEmpty()
                || !returnedId.equals(selected.vendorId)) {
            throw new IllegalArgumentException("Selected vendor pair nahi hua.");
        }
        String expiresAt = TextNormalizer.clean(
                response.optString("expires_at", response.optString("expiresAt")), 60);
        if (expiresAt.isEmpty()) {
            throw new IllegalArgumentException("Secure session expiry missing hai.");
        }
        VendorSession session = new VendorSession(
                token,
                returnedId,
                returnedId,
                returnedName,
                "",
                expiresAt,
                false);
        if (!session.isUsable()) throw new IllegalArgumentException("Secure session invalid hai.");
        return session;
    }

    static long lastSequence(JSONObject response) {
        return Math.max(0, response.optLong(
                "last_sequence",
                response.optLong("lastSequence", 0)));
    }
}
