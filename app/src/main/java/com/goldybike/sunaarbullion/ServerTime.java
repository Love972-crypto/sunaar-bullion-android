package com.goldybike.sunaarbullion;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;

final class ServerTime {
    private static final DateTimeFormatter IST_DISPLAY = DateTimeFormatter
            .ofPattern("dd MMM yyyy, hh:mm:ss a", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Kolkata"));
    private static final Pattern RFC3339_UTC = Pattern.compile(
            "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,9})?Z");

    private ServerTime() {}

    static Instant parse(String value) {
        String clean = value == null ? "" : value;
        if (!clean.equals(TextNormalizer.clean(clean, 60))
                || !RFC3339_UTC.matcher(clean).matches()) {
            throw new IllegalArgumentException("Quote timestamp invalid hai.");
        }
        try {
            return Instant.parse(clean);
        } catch (DateTimeParseException error) {
            throw new IllegalArgumentException("Quote timestamp invalid hai.", error);
        }
    }

    static boolean isFresh(String quotedAt, String serverTime) {
        long quoteMs = parse(quotedAt).toEpochMilli();
        long serverMs = parse(serverTime).toEpochMilli();
        long ageMs = serverMs - quoteMs;
        return ageMs >= -60_000L && ageMs <= AppConstants.MAX_QUOTE_AGE_MS;
    }

    static String formatIst(String value) {
        return IST_DISPLAY.format(parse(value)) + " IST";
    }
}
