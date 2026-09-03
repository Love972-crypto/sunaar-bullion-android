package com.goldybike.sunaarbullion;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class LiveProductContract {
    private static final int MAX_PRODUCTS = 500;

    private LiveProductContract() {}

    static JSONObject request() throws Exception {
        return new JSONObject()
                .put("kind", "GET_LIVE_PRODUCTS")
                .put("client", AppConstants.APP_VERSION);
    }

    static List<LiveProduct> parse(JSONObject response) {
        JSONArray products = response.optJSONArray("products");
        String serverTime = ContractStrings.exact(response, "serverTime", 60);
        if (products == null) {
            JSONObject data = response.optJSONObject("data");
            if (data != null) {
                products = data.optJSONArray("products");
                if (serverTime.isEmpty()) {
                    serverTime = ContractStrings.exact(data, "serverTime", 60);
                }
            }
        }
        if (products == null || products.length() > MAX_PRODUCTS) {
            throw new IllegalArgumentException("Live product list verify nahi hui.");
        }
        ServerTime.parse(serverTime);

        Map<String, LiveProduct> uniqueKeys = new LinkedHashMap<>();
        Set<String> uniqueNames = new HashSet<>();
        String batchQuotedAt = null;
        for (int index = 0; index < products.length(); index++) {
            JSONObject item = products.optJSONObject(index);
            if (item == null) {
                throw new IllegalArgumentException("Live product list verify nahi hui.");
            }
            String key = ContractStrings.exact(item, "productKey", 180);
            String scripCode = ContractStrings.exact(item, "scripCode", 80);
            String name = ContractStrings.exact(item, "productName", 160);
            String price = ContractNumbers.decimal(item, "latestPrice");
            String quotedAt = ContractStrings.exact(item, "quotedAt", 60);
            if (!ProductIdentity.isValid(key, scripCode)
                    || name.isEmpty()
                    || !TextNormalizer.isPositiveDecimalAtMost(
                    price, AppConstants.MAX_ATTEMPT_QUOTED_PRICE)) {
                throw new IllegalArgumentException("Live product me invalid quote hai.");
            }
            if (!ServerTime.isFresh(quotedAt, serverTime)) {
                throw new IllegalArgumentException("Live quote 3 minutes se purana hai.");
            }
            if (batchQuotedAt == null) batchQuotedAt = quotedAt;
            else if (!batchQuotedAt.equals(quotedAt)) {
                throw new IllegalArgumentException("Live products ek hi quote batch ke nahi hain.");
            }
            String keyIdentity = key;
            String nameIdentity = name.toLowerCase(Locale.ROOT).replace(" ", "");
            if (uniqueKeys.containsKey(keyIdentity) || !uniqueNames.add(nameIdentity)) {
                throw new IllegalArgumentException("Live product list me duplicate item hai.");
            }
            uniqueKeys.put(keyIdentity, new LiveProduct(
                    key, scripCode, name, price, quotedAt));
        }
        if (uniqueKeys.isEmpty()) throw new IllegalArgumentException("Koi live product nahi mila.");

        List<LiveProduct> result = new ArrayList<>(uniqueKeys.values());
        result.sort(Comparator.comparing(
                product -> product.productName,
                String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(result);
    }

    static LiveProduct findByKey(List<LiveProduct> products, String selectedKey) {
        for (LiveProduct product : products) {
            if (product.productKey.equals(selectedKey)) return product;
        }
        throw new IllegalArgumentException("Selected product ab live list me nahi hai.");
    }
}
