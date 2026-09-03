package com.goldybike.sunaarbullion;

public final class AppConstants {
    public static final String APP_VERSION = "ANDROID-1.5.0";
    public static final String PARSER_VERSION = "ANDROID-1.5.0";
    public static final String COLLECTOR_HOST = "n8n-a1nf.srv1541408.hstgr.cloud";
    private static final String COLLECTOR_ORIGIN = "https://" + COLLECTOR_HOST;
    public static final String AUTH_ENDPOINT =
            COLLECTOR_ORIGIN + "/webhook/sunaar-bullion-auth";
    public static final String EVENT_ENDPOINT =
            COLLECTOR_ORIGIN + "/webhook/sunaar-bullion-events";
    public static final String ARIHANT_HOME = "https://www.arihantspot.in/LiveRates.html";
    public static final String ARIHANT_ORDERS = "https://www.arihantspot.in/www/Orders.htm";
    public static final String ARIHANT_TRADES = "https://www.arihantspot.in/www/Trades.htm";

    public static final String SOURCE_PENDING = "ARIHANT_ANDROID_PENDING_DOM";
    public static final String SOURCE_MARKET = "ARIHANT_ANDROID_TRADES_DOM";
    public static final String SOURCE_BUY_ATTEMPT = "ARIHANT_ANDROID_BUY_ATTEMPT";
    public static final String SOURCE_QUOTE = "SUNAAR_ANDROID_QUOTE";
    public static final String MODE_PENDING = "PENDING";
    public static final String MODE_MARKET = "MARKET";
    public static final String MODE_INTENT = "INTENT";
    public static final String ATTEMPT_STATUS_ATTEMPTED = "ATTEMPTED";
    public static final String ATTEMPT_STATUS_ERROR = "ERROR";
    public static final String QUOTE_STATUS_SUBMITTED = "QUOTE_SUBMITTED";
    public static final String QUOTE_STATUS_RECORDED = "QUOTE_RECORDED";
    public static final String NATIVE_INTENT_PATH = "/sunaar/purchase-intent";
    public static final String MAX_ATTEMPT_QUANTITY = "1000000";
    public static final String MAX_ATTEMPT_QUOTED_PRICE = "1000000000000";
    public static final int MAX_QUOTE_GRAMS = 1_000_000;
    public static final long MAX_QUOTE_AGE_MS = 3L * 60L * 1000L;

    public static final long VERIFICATION_WINDOW_MS = 3L * 60L * 1000L;

    private AppConstants() {}
}
