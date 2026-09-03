package com.goldybike.sunaarbullion;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class CanonicalJson {
    private CanonicalJson() {}

    public static String encode(Object value) {
        if (value == null || value == JSONObject.NULL) return "null";
        if (value instanceof JSONObject) return encodeObject((JSONObject) value);
        if (value instanceof JSONArray) return encodeArray((JSONArray) value);
        if (value instanceof Map<?, ?>) return encodeMap((Map<?, ?>) value);
        if (value instanceof Iterable<?>) return encodeIterable((Iterable<?>) value);
        if (value instanceof String || value instanceof Character) return quote(String.valueOf(value));
        if (value instanceof Boolean) return value.toString();
        if (value instanceof Number) {
            try {
                return JSONObject.numberToString((Number) value);
            } catch (JSONException error) {
                throw new IllegalArgumentException("JSON number is not finite", error);
            }
        }
        throw new IllegalArgumentException("Unsupported JSON value: " + value.getClass().getName());
    }

    private static String encodeObject(JSONObject object) {
        List<String> keys = new ArrayList<>();
        object.keys().forEachRemaining(keys::add);
        Collections.sort(keys);
        StringBuilder out = new StringBuilder("{");
        for (int index = 0; index < keys.size(); index++) {
            if (index > 0) out.append(',');
            String key = keys.get(index);
            out.append(quote(key)).append(':').append(encode(object.opt(key)));
        }
        return out.append('}').toString();
    }

    private static String encodeArray(JSONArray array) {
        StringBuilder out = new StringBuilder("[");
        for (int index = 0; index < array.length(); index++) {
            if (index > 0) out.append(',');
            out.append(encode(array.opt(index)));
        }
        return out.append(']').toString();
    }

    private static String encodeMap(Map<?, ?> map) {
        JSONObject object = new JSONObject();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String)) {
                throw new IllegalArgumentException("JSON object keys must be strings");
            }
            try {
                object.put((String) entry.getKey(), entry.getValue());
            } catch (JSONException error) {
                throw new IllegalArgumentException(error);
            }
        }
        return encodeObject(object);
    }

    private static String encodeIterable(Iterable<?> values) {
        JSONArray array = new JSONArray();
        for (Object value : values) array.put(value);
        return encodeArray(array);
    }

    // Matches JSON.stringify string escaping, which is also used by the n8n verifier.
    static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2).append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (Character.isHighSurrogate(character)
                            && index + 1 < value.length()
                            && Character.isLowSurrogate(value.charAt(index + 1))) {
                        out.append(character).append(value.charAt(++index));
                    } else if (character < 0x20 || Character.isSurrogate(character)) {
                        appendUnicodeEscape(out, character);
                    } else {
                        out.append(character);
                    }
            }
        }
        return out.append('"').toString();
    }

    private static void appendUnicodeEscape(StringBuilder out, char character) {
        final char[] hex = "0123456789abcdef".toCharArray();
        out.append("\\u")
                .append(hex[(character >>> 12) & 0xf])
                .append(hex[(character >>> 8) & 0xf])
                .append(hex[(character >>> 4) & 0xf])
                .append(hex[character & 0xf]);
    }
}
