package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.List;

public final class LiveProductContractTest {
    private static final String SERVER_TIME = "2026-08-24T06:30:00Z";
    private static final String QUOTED_AT = "2026-08-24T06:29:00Z";
    private static final String KEY_2710 = "ARIHANT:2710:hfjD4NBgmdU6";
    private static final String KEY_2692 = "ARIHANT:2692:DmA9LURNNkoa";

    @Test public void buildsExactLiveProductRequest() throws Exception {
        JSONObject request = LiveProductContract.request();
        assertEquals(2, request.length());
        assertEquals("GET_LIVE_PRODUCTS", request.getString("kind"));
        assertEquals("ANDROID-1.5.0", request.getString("client"));
    }

    @Test public void parsesRealKeysScripsAndPricesWithoutInferringMinimumQuantity()
            throws Exception {
        JSONObject response = response(SERVER_TIME,
                product(KEY_2710, "2710", "Gold 995 1 KG", "1 KG", "71450.00", QUOTED_AT),
                product(KEY_2692, "2692", "Gold 995 500 GM", "500 GM",
                        new BigDecimal("71451.50"), QUOTED_AT));
        List<LiveProduct> products = LiveProductContract.parse(response);
        assertEquals(2, products.size());
        assertEquals(KEY_2710, products.get(0).productKey);
        assertEquals("2710", products.get(0).scripCode);
        assertEquals("Gold 995 1 KG", products.get(0).toString());
        assertEquals("71450", products.get(0).latestPrice);
        assertEquals("71451.5", products.get(1).latestPrice);
    }

    @Test public void productSizeMetadataIsNotRequiredForAUsableQuote() throws Exception {
        JSONObject item = product(
                KEY_2710, "2710", "Gold 995 1 KG", "unused", "71450", QUOTED_AT);
        item.remove("lotSize");
        item.remove("lotSizeGrams");
        List<LiveProduct> products = LiveProductContract.parse(response(SERVER_TIME, item));
        assertEquals(1, products.size());
        assertEquals("Gold 995 1 KG", products.get(0).toString());
    }

    @Test public void requiresSingleFreshBatchAgainstServerTime() throws Exception {
        JSONObject mixed = response(SERVER_TIME,
                product(KEY_2710, "2710", "Gold 1 KG", "1 KG", "1", QUOTED_AT),
                product(KEY_2692, "2692", "Gold 500 GM", "500 GM", "2",
                        "2026-08-24T06:29:01Z"));
        LiveProductContract.parse(response(SERVER_TIME, product(
                KEY_2710, "2710", "Gold", "1 KG", "1", "2026-08-24T06:27:00Z")));
        LiveProductContract.parse(response(SERVER_TIME, product(
                KEY_2710, "2710", "Gold", "1 KG", "1", "2026-08-24T06:31:00Z")));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(mixed));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product(KEY_2710, "2710", "Gold", "1 KG", "1",
                        "2026-08-24T06:26:59.999Z"))));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product(KEY_2710, "2710", "Gold", "1 KG", "1",
                        "2026-08-24T06:31:00.001Z"))));
    }

    @Test public void timesMustBeExactUtcZStrings() throws Exception {
        JSONObject missing = response(SERVER_TIME, product(
                KEY_2710, "2710", "Gold", "1 KG", "1", QUOTED_AT));
        missing.remove("serverTime");
        JSONObject numeric = response(SERVER_TIME, product(
                KEY_2710, "2710", "Gold", "1 KG", "1", QUOTED_AT));
        numeric.put("serverTime", 123);
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(missing));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                "2026-08-24T06:30:00+00:00", product(
                        KEY_2710, "2710", "Gold", "1 KG", "1", QUOTED_AT))));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product(KEY_2710, "2710", "Gold", "1 KG", "1",
                        "2026-08-24 11:59:00"))));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(numeric));
    }

    @Test public void keyIsTiedLiterallyToUppercaseScrip() throws Exception {
        assertTrue(ProductIdentity.isValid("ARIHANT:44.12:AbCdEf123456", "44.12"));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product("ARIHANT:4412:AbCdEf123456", "44.12",
                        "Gold", "1 KG", "1", QUOTED_AT))));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product("ARIHANT:2710:shortSuffix", "2710",
                        "Gold", "1 KG", "1", QUOTED_AT))));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product(KEY_2710, "lower", "Gold", "1 KG", "1", QUOTED_AT))));
    }

    @Test public void rejectsLoosePriceAndDuplicateKey() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product(KEY_2710, "2710", "Gold", "1 KG", "₹71,450", QUOTED_AT))));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME, product(KEY_2710, "2710", "Gold", "1 KG", " 71450 ", QUOTED_AT))));
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME,
                product(KEY_2710, "2710", "Gold A", "1 KG", "1", QUOTED_AT),
                product(KEY_2710, "2710", "Gold B", "500 GM", "2", QUOTED_AT))));
    }

    @Test public void supportsFullCollectorProductNameLimit() throws Exception {
        String maxName = "N".repeat(160);
        List<LiveProduct> products = LiveProductContract.parse(response(
                SERVER_TIME,
                product(KEY_2710, "2710", maxName, "1 KG", "1", QUOTED_AT)));
        assertEquals(160, products.get(0).productName.length());
        assertThrows(IllegalArgumentException.class, () -> LiveProductContract.parse(response(
                SERVER_TIME,
                product(KEY_2710, "2710", maxName + "X", "1 KG", "1", QUOTED_AT))));
    }

    private static JSONObject response(String serverTime, JSONObject... products) throws Exception {
        JSONArray array = new JSONArray();
        for (JSONObject product : products) array.put(product);
        return new JSONObject().put("serverTime", serverTime).put("products", array);
    }

    private static JSONObject product(
            String key, String scrip, String name, String lotSize, Object price, String quotedAt
    ) throws Exception {
        return new JSONObject().put("productKey", key).put("scripCode", scrip)
                .put("productName", name).put("lotSize", lotSize)
                .put("latestPrice", price).put("quotedAt", quotedAt);
    }
}
