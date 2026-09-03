package com.goldybike.sunaarbullion;

/** Sanitizes only the text of an Arihant JavaScript alert; it never reads page fields. */
public final class ArihantAlertSanitizer {
    public static final int MAX_ERROR_LENGTH = 160;

    public static final String GENERIC_BUY_ERROR =
            "Arihant BUY error (sensitive alert details redacted)";

    private ArihantAlertSanitizer() {}

    public static String sanitize(String message) {
        String cleaned = TextNormalizer.clean(message, 500);
        return cleaned.isEmpty() ? "" : GENERIC_BUY_ERROR;
    }
}
