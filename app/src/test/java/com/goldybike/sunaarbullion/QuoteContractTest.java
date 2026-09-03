package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public final class QuoteContractTest {
    private static final String PRODUCT_KEY = "ARIHANT:2710:hfjD4NBgmdU6";
    private static final String SCRIP_CODE = "2710";
    private static final String EVENT_ID =
            "evt_123456789012345678901234567890123456";
    private static final String ATTEMPT_ID = "att_12345678";
    private static final String DEVICE_ID = "dev_123456789012345678901234";

    @Test public void createsExactGramAttemptWithExplicitUnit() throws Exception {
        JSONObject attempt = QuoteEventFactory.attemptPayload(
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, "500");

        assertEquals(9, attempt.length());
        assertEquals(AppConstants.QUOTE_STATUS_SUBMITTED, attempt.getString("status"));
        assertEquals(AppConstants.MODE_INTENT, attempt.getString("mode"));
        assertEquals("BUY", attempt.getString("side"));
        assertEquals(PRODUCT_KEY, attempt.getString("productKey"));
        assertEquals(SCRIP_CODE, attempt.getString("scripCode"));
        assertEquals("500", attempt.getString("quantity"));
        assertEquals("500", attempt.getString("quantityGrams"));
        assertEquals("GM", attempt.getString("quantityUnit"));
    }

    @Test public void wholeGramBoundsAreIndependentOfProductLabel() throws Exception {
        for (String accepted : new String[]{"1", "500", "1000", "1000000"}) {
            JSONObject attempt = QuoteEventFactory.attemptPayload(
                    ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, accepted);
            assertEquals(accepted, attempt.getString("quantityGrams"));
        }
        for (String rejected : new String[]{
                "0", "-1", "1.5", "1e3", "000500", "1000001", " 500 "}) {
            assertThrows(IllegalArgumentException.class,
                    () -> QuoteEventFactory.attemptPayload(
                            ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, rejected));
        }
        assertThrows(IllegalArgumentException.class, () -> QuoteEventFactory.attemptPayload(
                ATTEMPT_ID, " " + PRODUCT_KEY, SCRIP_CODE, "500"));
        assertThrows(IllegalArgumentException.class, () -> QuoteEventFactory.attemptPayload(
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE + " ", "500"));
    }

    @Test public void envelopeUsesSameCapturedAndAttemptedInstant() throws Exception {
        JSONObject envelope = QuoteEventFactory.envelope(
                QuoteEventFactory.attemptPayload(
                        ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, "500"),
                EVENT_ID, DEVICE_ID, "vendor-1", "V001", 9L, 1_756_015_740_000L);
        assertEquals(AppConstants.SOURCE_QUOTE, envelope.getString("source"));
        assertEquals(AppConstants.NATIVE_INTENT_PATH, envelope.getString("pagePath"));
        assertEquals(envelope.getString("capturedAt"), envelope.getString("attemptedAt"));
        assertEquals("ANDROID-1.5.0", envelope.getString("parserVersion"));
        assertEquals("ANDROID-1.5.0", envelope.getString("extensionVersion"));
    }

    @Test public void acceptsExactFreshGramAckAndOptionalDuplicate() throws Exception {
        QuoteSubmission submission = submission("500");
        JSONObject ack = ack(submission, "500", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z").put("duplicate", true);
        QuoteReceipt receipt = QuoteSubmissionClient.parseReceipt(ack, submission);

        assertEquals(EVENT_ID, receipt.eventId);
        assertEquals(PRODUCT_KEY, receipt.productKey);
        assertEquals("500", receipt.quantity);
        assertEquals("500", receipt.quantityGrams);
        assertEquals("GM", receipt.quantityUnit);
        assertEquals("71450.5", receipt.quotedPrice);
        assertTrue(receipt.duplicate);
        assertTrue(receipt.fresh);
    }

    @Test public void legacyRetryKeepsSignedQuantityButUsesAckGramsForDisplay()
            throws Exception {
        QuoteSubmission legacy = legacySubmission("2");
        QuoteReceipt receipt = QuoteSubmissionClient.parseReceipt(
                ack(legacy, "1000", "2026-08-24T06:29:00Z",
                        "2026-08-24T06:30:00Z"),
                legacy);

        assertEquals("2", receipt.quantity);
        assertEquals("1000", receipt.quantityGrams);
        assertEquals("GM", receipt.quantityUnit);
    }

    @Test public void staleDuplicateIsProofButCannotOpenArihant() throws Exception {
        QuoteSubmission submission = submission("500");
        QuoteReceipt receipt = QuoteSubmissionClient.parseReceipt(
                ack(submission, "500", "2026-08-24T06:25:00Z",
                        "2026-08-24T06:30:00Z").put("duplicate", true),
                submission);
        assertTrue(receipt.duplicate);
        assertFalse(receipt.fresh);
    }

    @Test public void rejectsNonExactOrMismatchedGramAck() throws Exception {
        QuoteSubmission submission = submission("500");
        JSONObject paddedId = ack(submission, "500", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z").put("eventId", EVENT_ID + " ");
        JSONObject numericQuantity = ack(submission, "500", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z").put("quantity", 500);
        JSONObject wrongGrams = ack(submission, "1000", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z");
        JSONObject wrongUnit = ack(submission, "500", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z").put("quantityUnit", "KG");
        JSONObject offsetTime = ack(submission, "500", "2026-08-24T06:29:00+00:00",
                "2026-08-24T06:30:00Z");
        JSONObject missingServer = ack(submission, "500", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z");
        missingServer.remove("serverTime");
        JSONObject wrongKey = ack(submission, "500", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z").put(
                "productKey", "ARIHANT:2710:AAAAAAAAAAAA");
        JSONObject paddedPrice = ack(submission, "500", "2026-08-24T06:29:00Z",
                "2026-08-24T06:30:00Z").put("quotedPrice", " 71450.50 ");

        for (JSONObject invalid : new JSONObject[]{
                paddedId, numericQuantity, wrongGrams, wrongUnit, offsetTime,
                missingServer, wrongKey, paddedPrice}) {
            assertThrows(IllegalArgumentException.class,
                    () -> QuoteSubmissionClient.parseReceipt(invalid, submission));
        }
    }

    @Test public void supportsCollectorProductNameLimit() throws Exception {
        QuoteSubmission submission = submission("500");
        String maxName = "A".repeat(160);
        QuoteReceipt receipt = QuoteSubmissionClient.parseReceipt(
                ack(submission, "500", "2026-08-24T06:29:00Z",
                        "2026-08-24T06:30:00Z").put("productName", maxName),
                submission);
        assertEquals(160, receipt.productName.length());
        assertThrows(IllegalArgumentException.class, () -> QuoteSubmissionClient.parseReceipt(
                ack(submission, "500", "2026-08-24T06:29:00Z",
                        "2026-08-24T06:30:00Z").put("productName", maxName + "B"),
                submission));
    }

    @Test public void classifiesHttpFailuresForIdempotentRetry() throws Exception {
        assertEquals(QuoteHttpException.Kind.AUTH,
                QuoteSubmissionClient.classifyHttpError(401));
        assertEquals(QuoteHttpException.Kind.AUTH,
                QuoteSubmissionClient.classifyHttpError(403));
        assertEquals(QuoteHttpException.Kind.RETRYABLE,
                QuoteSubmissionClient.classifyHttpError(302));
        assertEquals(QuoteHttpException.Kind.RETRYABLE,
                QuoteSubmissionClient.classifyHttpError(429));
        assertEquals(QuoteHttpException.Kind.RETRYABLE,
                QuoteSubmissionClient.classifyHttpError(503));
        assertEquals(QuoteHttpException.Kind.DEFINITIVE,
                QuoteSubmissionClient.classifyHttpError(400));
        assertTrue(QuoteSubmissionClient.isProductRolled(409,
                new JSONObject().put("code", "PRODUCT_ROLLED")));
        assertFalse(QuoteSubmissionClient.isProductRolled(409,
                new JSONObject().put("code", " PRODUCT_ROLLED")));
        assertTrue(LiveProductClient.isAuthenticationStatus(401));
        assertTrue(LiveProductClient.isAuthenticationStatus(403));
        assertFalse(LiveProductClient.isAuthenticationStatus(429));
    }

    @Test public void formatsServerQuoteTimeInIndia() {
        assertEquals("24 Aug 2026, 12:00:00 PM IST",
                ServerTime.formatIst("2026-08-24T06:30:00Z"));
    }

    private static QuoteSubmission submission(String grams) throws Exception {
        JSONObject attempt = QuoteEventFactory.attemptPayload(
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, grams);
        JSONObject envelope = QuoteEventFactory.envelope(
                attempt, EVENT_ID, DEVICE_ID, "vendor-1", "V001", 1L,
                1_756_015_740_000L);
        return new QuoteSubmission(
                new SignedEvent(envelope, "A".repeat(86)),
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE,
                grams, grams, GramQuantity.UNIT);
    }

    private static QuoteSubmission legacySubmission(String quantity) throws Exception {
        JSONObject attempt = new JSONObject()
                .put("attemptId", ATTEMPT_ID)
                .put("status", AppConstants.QUOTE_STATUS_SUBMITTED)
                .put("mode", AppConstants.MODE_INTENT)
                .put("side", "BUY")
                .put("productKey", PRODUCT_KEY)
                .put("scripCode", SCRIP_CODE)
                .put("quantity", quantity);
        JSONObject envelope = QuoteEventFactory.envelope(
                attempt, EVENT_ID, DEVICE_ID, "vendor-1", "V001", 1L,
                1_756_015_740_000L);
        envelope.put("parserVersion", "ANDROID-1.4.1");
        envelope.put("extensionVersion", "ANDROID-1.4.1");
        return new QuoteSubmission(
                new SignedEvent(envelope, "A".repeat(86)),
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, quantity, "", "");
    }

    private static JSONObject ack(
            QuoteSubmission submission,
            String quantityGrams,
            String quotedAt,
            String serverTime
    ) throws Exception {
        return new JSONObject()
                .put("status", AppConstants.QUOTE_STATUS_RECORDED)
                .put("eventId", submission.signedEvent.eventId())
                .put("attemptId", submission.attemptId)
                .put("productKey", submission.productKey)
                .put("productName", "Gold 995 Indian 1 KG")
                .put("quantity", submission.quantity)
                .put("quantityGrams", quantityGrams)
                .put("quantityUnit", GramQuantity.UNIT)
                .put("quotedPrice", "71450.50")
                .put("quotedAt", quotedAt)
                .put("serverTime", serverTime);
    }
}
