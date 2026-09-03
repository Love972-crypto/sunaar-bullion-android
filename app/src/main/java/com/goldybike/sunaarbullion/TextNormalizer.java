package com.goldybike.sunaarbullion;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextNormalizer {
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    private TextNormalizer() {}

    public static String clean(String value, int maxLength) {
        String input = value == null ? "" : value;
        StringBuilder out = new StringBuilder(Math.min(input.length(), maxLength));
        boolean previousSpace = false;
        for (int index = 0; index < input.length() && out.length() < maxLength; index++) {
            char character = input.charAt(index);
            if (character <= 31 || character == 127 || Character.isWhitespace(character)) {
                if (!previousSpace && out.length() > 0) out.append(' ');
                previousSpace = true;
            } else {
                out.append(character);
                previousSpace = false;
            }
        }
        return out.toString().trim();
    }

    public static String decimal(String value) {
        Matcher matcher = NUMBER.matcher(clean(value, 60).replace(",", ""));
        if (!matcher.find()) return "";
        try {
            return new BigDecimal(matcher.group()).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException ignored) {
            return "";
        }
    }

    public static String side(String value) {
        String normalized = clean(value, 12).toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "");
        if ("B".equals(normalized) || "BUY".equals(normalized)) return "BUY";
        if ("S".equals(normalized) || "SELL".equals(normalized)) return "SELL";
        return normalized;
    }

    public static String symbolKey(String value) {
        return clean(value, 80).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    public static boolean isPositiveDecimal(String value) {
        try {
            return new BigDecimal(decimal(value)).compareTo(BigDecimal.ZERO) > 0;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    public static boolean isPositiveDecimalAtMost(String value, String maximum) {
        try {
            BigDecimal parsed = new BigDecimal(decimal(value));
            return parsed.compareTo(BigDecimal.ZERO) > 0
                    && parsed.compareTo(new BigDecimal(maximum)) <= 0;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }
}
