package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class AttemptReportingTest {
    @Test
    public void buildsExactCollectorAttemptShape() throws Exception {
        PurchaseIntent intent = intent();
        JSONObject payload = EventFactory.attemptPayload(
                intent, AppConstants.ATTEMPT_STATUS_ATTEMPTED, "ignored");

        Set<String> actualKeys = new HashSet<>();
        payload.keys().forEachRemaining(actualKeys::add);
        assertEquals(new HashSet<>(Arrays.asList(
                "attemptId", "symbol", "scripCode", "side", "quantity", "quotedPrice",
                "mode", "status", "errorMessage", "quantityGrams", "quantityUnit")),
                actualKeys);
        assertEquals("att_12345678", payload.getString("attemptId"));
        assertEquals("GOLD 995", payload.getString("symbol"));
        assertEquals("GOLD995", payload.getString("scripCode"));
        assertEquals("BUY", payload.getString("side"));
        assertEquals("2", payload.getString("quantity"));
        assertEquals("2", payload.getString("quantityGrams"));
        assertEquals("GM", payload.getString("quantityUnit"));
        assertEquals("71450", payload.getString("quotedPrice"));
        assertEquals("PENDING", payload.getString("mode"));
        assertEquals("ATTEMPTED", payload.getString("status"));
        assertEquals("", payload.getString("errorMessage"));
    }

    @Test
    public void errorPayloadIsBoundedAndRedactsSecretLikeAlertValues() throws Exception {
        String raw = "Order failed\nOTP: 654321 password=secret 4111 1111 1111 1111 "
                + "x".repeat(300);
        JSONObject payload = EventFactory.attemptPayload(
                intent(), AppConstants.ATTEMPT_STATUS_ERROR, raw);
        String sanitized = payload.getString("errorMessage");

        assertEquals("ERROR", payload.getString("status"));
        assertTrue(sanitized.length() <= ArihantAlertSanitizer.MAX_ERROR_LENGTH);
        assertEquals("Arihant BUY error (sensitive alert details redacted)", sanitized);
        assertFalse(sanitized.contains("654321"));
        assertFalse(sanitized.contains("secret"));
        assertFalse(sanitized.contains("4111"));
        assertFalse(sanitized.contains("\n"));
    }

    @Test
    public void failsClosedForMultiTokenOtpAndUnlabelledSecrets() {
        String passwordAlert = ArihantAlertSanitizer.sanitize(
                "Order failed; password: my secret phrase");
        String otpAlert = ArihantAlertSanitizer.sanitize(
                "OTP code 654321 was rejected");
        String spacedOtpAlert = ArihantAlertSanitizer.sanitize(
                "one time password: 123 456");
        String tokenAlert = ArihantAlertSanitizer.sanitize(
                "Request failed for ABCDEFGHIJKLMNOPQRSTUVWXYZ123456");
        String verificationCode = ArihantAlertSanitizer.sanitize(
                "Verification code 654321");
        String sessionCookie = ArihantAlertSanitizer.sanitize(
                "session=abc123");
        String username = ArihantAlertSanitizer.sanitize(
                "username: lovepreet");

        for (String sanitized : Arrays.asList(
                passwordAlert, otpAlert, spacedOtpAlert, tokenAlert,
                verificationCode, sessionCookie, username)) {
            assertEquals(ArihantAlertSanitizer.GENERIC_BUY_ERROR, sanitized);
        }
    }

    @Test
    public void buildsExactAttemptEnvelopeWithoutTradeAliases() throws Exception {
        PurchaseIntent intent = intent();
        JSONObject attempt = EventFactory.attemptPayload(
                intent, AppConstants.ATTEMPT_STATUS_ATTEMPTED, "");
        JSONObject envelope = EventFactory.attemptEnvelope(
                intent, attempt, "evt_attempt", "dev_1", "vendor_1", "BTAO",
                42, 1_800_000_000_010L);

        Set<String> actualKeys = new HashSet<>();
        envelope.keys().forEachRemaining(actualKeys::add);
        assertEquals(new HashSet<>(Arrays.asList(
                "schemaVersion", "eventId", "deviceId", "vendorId", "vendorCode", "sequence",
                "source", "capturedAt", "attemptedAt", "parserVersion", "extensionVersion",
                "pagePath", "attempt")), actualKeys);
        assertEquals("ARIHANT_ANDROID_BUY_ATTEMPT", envelope.getString("source"));
        assertEquals("/www/BuySell.htm", envelope.getString("pagePath"));
        assertEquals(AppConstants.PARSER_VERSION, envelope.getString("parserVersion"));
        assertEquals(AppConstants.APP_VERSION, envelope.getString("extensionVersion"));
        assertEquals(attempt.toString(), envelope.getJSONObject("attempt").toString());
        assertFalse(envelope.has("trade"));
        assertFalse(envelope.has("attemptId"));
    }

    @Test
    public void acceptsBlankNumbersForArihantValidationFailure() throws Exception {
        PurchaseIntent intent = new PurchaseIntent(
                "att_12345678", "nonce", "MARKET", "", "",
                "", "", 1_800_000_000_000L,
                "2027-01-15T08:00:00Z", 1_800_000_180_000L);
        JSONObject payload = EventFactory.attemptPayload(
                intent, AppConstants.ATTEMPT_STATUS_ERROR, "Quantity is required");

        assertEquals("", payload.getString("quantity"));
        assertFalse(payload.has("quantityGrams"));
        assertFalse(payload.has("quantityUnit"));
        assertEquals("", payload.getString("quotedPrice"));
        assertEquals("", payload.getString("symbol"));
        assertEquals("", payload.getString("scripCode"));
    }

    @Test public void observedArihantGramQuantityIsNotMultipliedByProductLabel()
            throws Exception {
        PurchaseIntent intent = new PurchaseIntent(
                "att_12345678", "nonce", "MARKET", "GOLD 995 (1KG)", "GOLD995",
                "500", "71450", 1_800_000_000_000L,
                "2027-01-15T08:00:00Z", 1_800_000_180_000L);

        JSONObject payload = EventFactory.attemptPayload(
                intent, AppConstants.ATTEMPT_STATUS_ATTEMPTED, "");

        assertEquals("500", payload.getString("quantity"));
        assertEquals("500", payload.getString("quantityGrams"));
        assertEquals("GM", payload.getString("quantityUnit"));
    }

    @Test
    public void rejectsInvalidStatusAndEmptyError() {
        assertThrows(IllegalArgumentException.class,
                () -> EventFactory.attemptPayload(intent(), "CONFIRMED", "ok"));
        assertThrows(IllegalArgumentException.class,
                () -> EventFactory.attemptPayload(
                        intent(), AppConstants.ATTEMPT_STATUS_ERROR, " \n "));
    }

    private static PurchaseIntent intent() {
        return new PurchaseIntent(
                "att_12345678", "nonce", "PENDING", "GOLD 995", "GOLD995",
                "2.00", "71,450.00", 1_800_000_000_000L,
                "2027-01-15T08:00:00Z", 1_800_000_180_000L);
    }
}
