package com.goldybike.sunaarbullion;

import org.json.JSONObject;

import java.math.BigDecimal;
import java.math.BigInteger;

final class ContractNumbers {
    private ContractNumbers() {}

    static String decimal(JSONObject object, String key) {
        Object raw = object == null ? null : object.opt(key);
        String text = exactNumberText(raw);
        if (!text.matches("(?:0|[1-9]\\d*)(?:\\.\\d+)?")) return "";
        try {
            return new BigDecimal(text).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException error) {
            return "";
        }
    }

    static String positiveInteger(JSONObject object, String key, int maximum) {
        Object raw = object == null ? null : object.opt(key);
        String text = exactNumberText(raw);
        if (!text.matches("[1-9]\\d*")) return "";
        try {
            BigInteger parsed = new BigInteger(text);
            if (parsed.compareTo(BigInteger.valueOf(maximum)) > 0) return "";
            return parsed.toString();
        } catch (NumberFormatException error) {
            return "";
        }
    }

    private static String exactNumberText(Object raw) {
        if (raw == null || raw == JSONObject.NULL) return "";
        if (!(raw instanceof String) && !(raw instanceof Number)) return "";
        String text;
        if (raw instanceof String) {
            String stringValue = (String) raw;
            text = TextNormalizer.clean(stringValue, 80);
            if (!stringValue.equals(text)) return "";
        } else {
            text = String.valueOf(raw);
        }
        if (text.isEmpty()
                || text.startsWith("+")
                || text.contains("e")
                || text.contains("E")
                || text.equals("NaN")
                || text.contains("Infinity")) return "";
        return text;
    }
}
