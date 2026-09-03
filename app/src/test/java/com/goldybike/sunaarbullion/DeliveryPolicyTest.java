package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

public class DeliveryPolicyTest {
    @Test
    public void onlyExactPositiveAckRemovesEvent() throws Exception {
        JSONObject ack = new JSONObject().put("status", "REPORTED").put("eventId", "evt_1");
        assertEquals(DeliveryPolicy.Action.ACK, DeliveryPolicy.classify(200, ack, "evt_1"));
        assertEquals(DeliveryPolicy.Action.RETRY, DeliveryPolicy.classify(200, ack, "evt_2"));
    }

    @Test
    public void duplicateRequiresExactEventAndOtherConflictRequiresRepair() throws Exception {
        JSONObject duplicate = new JSONObject().put("code", "EVENT_DUPLICATE").put("eventId", "evt_1");
        assertEquals(DeliveryPolicy.Action.ACK, DeliveryPolicy.classify(409, duplicate, "evt_1"));
        assertEquals(DeliveryPolicy.Action.SEQUENCE_CONFLICT,
                DeliveryPolicy.classify(409, duplicate, "evt_other"));
    }

    @Test
    public void businessConflictIsRetainedAsRejectedRecord() throws Exception {
        JSONObject conflict = new JSONObject().put("code", "ORDER_ID_CONFLICT").put("eventId", "evt_1");
        assertEquals(DeliveryPolicy.Action.TERMINAL_REJECT,
                DeliveryPolicy.classify(422, conflict, "evt_1"));
    }
}
