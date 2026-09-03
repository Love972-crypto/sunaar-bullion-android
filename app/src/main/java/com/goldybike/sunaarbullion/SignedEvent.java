package com.goldybike.sunaarbullion;

import org.json.JSONException;
import org.json.JSONObject;

public final class SignedEvent {
    public final JSONObject envelope;
    public final String signature;

    public SignedEvent(JSONObject envelope, String signature) {
        this.envelope = envelope;
        this.signature = signature;
    }

    public String eventId() {
        return envelope.optString("eventId");
    }

    public long sequence() {
        return envelope.optLong("sequence", -1);
    }

    public JSONObject requestBody() throws JSONException {
        return new JSONObject(envelope.toString()).put("signature", signature);
    }
}
