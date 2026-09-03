package com.goldybike.sunaarbullion;

final class GramQuantity {
    static final String UNIT = "GM";

    private GramQuantity() {}

    static String normalizeWhole(String value) {
        String clean = TextNormalizer.clean(value, 10);
        if (value == null || !value.equals(clean)) return "";
        if (!clean.matches("[1-9]\\d{0,6}")) return "";
        try {
            int grams = Integer.parseInt(clean);
            return grams <= AppConstants.MAX_QUOTE_GRAMS ? Integer.toString(grams) : "";
        } catch (NumberFormatException error) {
            return "";
        }
    }

    static String normalizeObserved(String value) {
        String grams = TextNormalizer.decimal(value);
        return TextNormalizer.isPositiveDecimalAtMost(
                grams, Integer.toString(AppConstants.MAX_QUOTE_GRAMS)) ? grams : "";
    }

    static void addObservedFields(org.json.JSONObject payload, String rawQuantity)
            throws Exception {
        String grams = normalizeObserved(rawQuantity);
        payload.put("quantity", grams.isEmpty()
                ? TextNormalizer.clean(rawQuantity, 40) : grams);
        if (!grams.isEmpty()) {
            payload.put("quantityGrams", grams);
            payload.put("quantityUnit", UNIT);
        }
    }
}
