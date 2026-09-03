package com.goldybike.sunaarbullion;

import org.json.JSONObject;

final class ContractStrings {
    private ContractStrings() {}

    static String exact(JSONObject object, String key, int maximumLength) {
        Object raw = object == null ? null : object.opt(key);
        if (!(raw instanceof String)) return "";
        String value = (String) raw;
        String clean = TextNormalizer.clean(value, maximumLength);
        return value.equals(clean) ? value : "";
    }
}
