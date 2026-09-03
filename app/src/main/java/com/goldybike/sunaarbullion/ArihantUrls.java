package com.goldybike.sunaarbullion;

import android.net.Uri;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

public final class ArihantUrls {
    public static final String BUY_PATH = "/www/BuySell.htm";
    public static final String ORDERS_PATH = "/www/Orders.htm";
    public static final String TRADES_PATH = "/www/Trades.htm";
    public static final Set<String> ALLOWED_ORIGINS = Set.of("https://www.arihantspot.in");

    private ArihantUrls() {}

    public static boolean isTrustedOrigin(Uri origin) {
        if (origin == null) return false;
        return "https".equalsIgnoreCase(origin.getScheme())
                && isTrustedHost(origin.getHost())
                && (origin.getPort() == -1 || origin.getPort() == 443);
    }

    public static boolean isTrustedUrl(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && isTrustedHost(uri.getHost())
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && uri.getUserInfo() == null;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static boolean isTrustedHost(String host) {
        return "www.arihantspot.in".equalsIgnoreCase(host);
    }

    public static String pathOf(String rawUrl) {
        try {
            String path = URI.create(rawUrl).getPath();
            return path == null ? "" : path;
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    public static boolean pathEquals(String actual, String expected) {
        return String.valueOf(actual).toLowerCase(Locale.ROOT)
                .equals(expected.toLowerCase(Locale.ROOT));
    }

    public static boolean isBuyPage(String rawUrl) {
        return isTrustedUrl(rawUrl) && pathEquals(pathOf(rawUrl), BUY_PATH);
    }

    public static boolean isLedgerPage(String rawUrl) {
        if (!isTrustedUrl(rawUrl)) return false;
        String path = pathOf(rawUrl);
        return pathEquals(path, ORDERS_PATH) || pathEquals(path, TRADES_PATH);
    }
}
