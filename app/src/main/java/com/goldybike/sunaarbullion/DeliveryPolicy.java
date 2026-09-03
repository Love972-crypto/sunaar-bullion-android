package com.goldybike.sunaarbullion;

import org.json.JSONObject;

public final class DeliveryPolicy {
    public enum Action {
        ACK,
        RETRY,
        TERMINAL_REJECT,
        SEQUENCE_CONFLICT,
        AUTH_REQUIRED
    }

    private DeliveryPolicy() {}

    public static Action classify(int httpStatus, JSONObject data, String expectedEventId) {
        String responseEventId = data == null ? "" : data.optString("eventId");
        String status = data == null ? "" : data.optString("status");
        String code = data == null ? "" : data.optString("code");
        boolean exactEvent = !expectedEventId.isEmpty() && expectedEventId.equals(responseEventId);

        if (httpStatus >= 200 && httpStatus < 300) {
            return exactEvent && "REPORTED".equals(status) ? Action.ACK : Action.RETRY;
        }
        if (httpStatus == 409) {
            return exactEvent && "EVENT_DUPLICATE".equals(code) ? Action.ACK : Action.SEQUENCE_CONFLICT;
        }
        if (httpStatus == 401 || httpStatus == 403) return Action.AUTH_REQUIRED;
        if (httpStatus == 400 || httpStatus == 404 || httpStatus == 413 || httpStatus == 422) {
            return Action.TERMINAL_REJECT;
        }
        return Action.RETRY;
    }
}
