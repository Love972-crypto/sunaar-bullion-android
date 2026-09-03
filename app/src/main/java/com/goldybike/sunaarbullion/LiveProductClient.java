package com.goldybike.sunaarbullion;

import org.json.JSONObject;

import java.util.List;

public final class LiveProductClient {
    private final NetworkClient networkClient = new NetworkClient();

    public List<LiveProduct> fetch(VendorSession session) throws Exception {
        if (session == null || !session.isUsable()) {
            throw new SecurityException("Vendor session expired hai.");
        }
        NetworkClient.Response response;
        try {
            response = networkClient.post(
                    AppConstants.AUTH_ENDPOINT,
                    LiveProductContract.request(),
                    session.token);
        } catch (SecurityException securityError) {
            throw securityError;
        } catch (Exception transportError) {
            throw new LiveProductTransportException(transportError);
        }
        if (!response.isSuccessful()) {
            JSONObject data = response.data;
            String message = TextNormalizer.clean(data.optString("message"), 180);
            if (isAuthenticationStatus(response.status)) {
                throw new CollectorAuthenticationException(message.isEmpty()
                        ? "Vendor session repair required hai." : message);
            }
            throw new IllegalArgumentException(message.isEmpty()
                    ? "Latest live products load nahi hue." : message);
        }
        return LiveProductContract.parse(response.data);
    }

    static boolean isAuthenticationStatus(int status) {
        return status == 401 || status == 403;
    }
}
