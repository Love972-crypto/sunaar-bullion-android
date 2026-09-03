package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.json.JSONObject;
import org.junit.Test;

public final class GramQuantityTest {
    @Test public void observedNumericQuantityGetsExplicitGramFields() throws Exception {
        JSONObject payload = new JSONObject();
        GramQuantity.addObservedFields(payload, "500.00");

        assertEquals("500", payload.getString("quantity"));
        assertEquals("500", payload.getString("quantityGrams"));
        assertEquals("GM", payload.getString("quantityUnit"));
    }

    @Test public void unparseableObservedQuantityIsBoundedAndDoesNotClaimGrams()
            throws Exception {
        JSONObject payload = new JSONObject();
        GramQuantity.addObservedFields(payload, "not populated");

        assertEquals("not populated", payload.getString("quantity"));
        assertFalse(payload.has("quantityGrams"));
        assertFalse(payload.has("quantityUnit"));
    }
}
