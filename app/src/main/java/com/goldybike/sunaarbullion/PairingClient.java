package com.goldybike.sunaarbullion;

import android.content.Context;

import org.json.JSONObject;

import java.util.List;

public final class PairingClient {
    private final SecureIdentity identity;
    private final SessionStore sessionStore;
    private final NetworkClient networkClient;
    private final OutboxStore outboxStore;

    public PairingClient(Context context) {
        identity = new SecureIdentity(context);
        sessionStore = new SessionStore(context);
        networkClient = new NetworkClient();
        outboxStore = new OutboxStore(context);
    }

    public List<VendorOption> listVendors() throws Exception {
        NetworkClient.Response response = networkClient.post(
                AppConstants.AUTH_ENDPOINT,
                VendorContract.listRequest(),
                "");
        if (!response.isSuccessful()) throw collectorError(
                response.data,
                "Vendor list load nahi hui.");
        return VendorContract.parseVendors(response.data);
    }

    public VendorSession pair(VendorOption selectedVendor) throws Exception {
        if (selectedVendor == null
                || TextNormalizer.clean(selectedVendor.vendorId, 80).isEmpty()
                || TextNormalizer.clean(selectedVendor.vendorName, 100).isEmpty()) {
            throw new IllegalArgumentException("Vendor select karein.");
        }
        String pendingVendorId = outboxStore.pendingVendorId();
        if (!pendingVendorId.isEmpty() && !pendingVendorId.equals(selectedVendor.vendorId)) {
            throw new IllegalArgumentException(
                    "Pending BUY selected vendor ka nahi hai. Pehle sync karein.");
        }
        VendorSession currentSession = sessionStore.get();
        if (outboxStore.count() > 0 && currentSession != null
                && !currentSession.vendorId.equals(selectedVendor.vendorId)) {
            throw new IllegalArgumentException(
                    "Pending BUY pehle selected vendor ke saath sync karein.");
        }

        String deviceId = identity.deviceId();
        JSONObject request = VendorContract.pairRequest(
                selectedVendor,
                deviceId,
                identity.publicJwk());
        NetworkClient.Response response = networkClient.post(AppConstants.AUTH_ENDPOINT, request, "");
        if (!response.isSuccessful()) {
            throw collectorError(response.data, "Selected vendor pair nahi hua.");
        }
        VendorSession session = VendorContract.parsePairResponse(response.data, selectedVendor);
        if (!pendingVendorId.isEmpty() && !pendingVendorId.equals(session.vendorId)) {
            throw new IllegalArgumentException(
                    "Pending BUY doosre vendor ka hai. Pehle admin se contact karein.");
        }
        sessionStore.reconcileSequence(VendorContract.lastSequence(response.data));
        sessionStore.save(session);
        return session;
    }

    static IllegalArgumentException collectorError(JSONObject data, String fallback) {
        String message = TextNormalizer.clean(data.optString("message"), 180);
        String code = data.optString(
                "code",
                data.optString("error_code", data.optString("errorCode")));
        JSONObject error = data.optJSONObject("error");
        if (code.isEmpty() && error != null) code = error.optString("code");
        code = TextNormalizer.clean(code, 80);
        String detail = message.isEmpty() ? fallback : message;
        if (!code.isEmpty()) detail += " [" + code + "]";
        return new IllegalArgumentException(detail);
    }
}
