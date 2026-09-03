package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public final class PendingQuoteStoreTest {
    private static final String PRODUCT_KEY = "ARIHANT:2710:hfjD4NBgmdU6";
    private static final String SCRIP_CODE = "2710";
    private static final String EVENT_ID =
            "evt_123456789012345678901234567890123456";
    private static final String ATTEMPT_ID = "att_12345678";
    private static final String DEVICE_ID = "dev_123456789012345678901234";

    @Test public void roundTripsExactPendingGramSubmission() throws Exception {
        PendingQuoteRecord original = gramRecord("Gold 995 Indian 1 KG", "500");
        JSONObject stored = original.toJson();
        PendingQuoteRecord restored = PendingQuoteRecord.fromJson(stored);

        assertEquals(2, stored.getInt("schemaVersion"));
        assertTrue(restored.sameSignedSubmission(original.submission));
        assertEquals(EVENT_ID, restored.submission.signedEvent.eventId());
        assertEquals(PRODUCT_KEY, restored.submission.productKey);
        assertEquals("500", restored.submission.quantity);
        assertEquals("500", restored.submission.quantityGrams);
        assertEquals("GM", restored.submission.quantityUnit);
        assertEquals("vendor-1", restored.vendorId());
        assertEquals("Gold 995 Indian 1 KG", restored.productName);
        assertFalse(restored.submission.isLegacyQuote());
    }

    @Test public void decodesLegacyPendingWithoutMutatingSignedEnvelopeOrSignature()
            throws Exception {
        JSONObject originalStored = legacyStored("2", "1 KG");
        String originalEnvelope = CanonicalJson.encode(
                originalStored.getJSONObject("envelope"));
        String originalSignature = originalStored.getString("signature");

        PendingQuoteRecord restored = PendingQuoteRecord.fromJson(originalStored);
        JSONObject roundTripped = restored.toJson();

        assertTrue(restored.submission.isLegacyQuote());
        assertEquals("2", restored.submission.quantity);
        assertEquals("", restored.submission.quantityGrams);
        assertEquals("", restored.submission.quantityUnit);
        assertEquals(originalEnvelope,
                CanonicalJson.encode(roundTripped.getJSONObject("envelope")));
        assertEquals(originalSignature, roundTripped.getString("signature"));
        assertEquals(1, roundTripped.getInt("schemaVersion"));
        assertEquals("1 KG", roundTripped.getString("lotSize"));
    }

    @Test public void persistedCodecFailsClosedOnMissingOrCorruptCiphertext() throws Exception {
        assertNull(PendingQuoteStore.decodePersisted(null, false));
        assertThrows(IllegalStateException.class,
                () -> PendingQuoteStore.decodePersisted(null, true));
        assertThrows(IllegalStateException.class,
                () -> PendingQuoteStore.decodePersisted("not-json", true));

        JSONObject tampered = gramRecord("Gold", "500").toJson();
        tampered.getJSONObject("envelope").put("source", "OTHER");
        assertThrows(IllegalStateException.class,
                () -> PendingQuoteStore.decodePersisted(tampered.toString(), true));
    }

    @Test public void persistedRecordRejectsAddedOrMismatchedGramFields() throws Exception {
        JSONObject extra = gramRecord("Gold", "500").toJson().put("unexpected", true);
        assertThrows(IllegalArgumentException.class, () -> PendingQuoteRecord.fromJson(extra));

        JSONObject padded = gramRecord("Gold", "500").toJson();
        padded.getJSONObject("envelope").getJSONObject("attempt")
                .put("productKey", " " + PRODUCT_KEY);
        assertThrows(IllegalArgumentException.class, () -> PendingQuoteRecord.fromJson(padded));

        JSONObject mismatch = gramRecord("Gold", "500").toJson();
        mismatch.getJSONObject("envelope").getJSONObject("attempt")
                .put("quantityGrams", "1000");
        assertThrows(IllegalArgumentException.class, () -> PendingQuoteRecord.fromJson(mismatch));
    }

    @Test public void supportsFullProductNameWithoutChangingSignedSubmission()
            throws Exception {
        PendingQuoteRecord original = gramRecord("P".repeat(160), "500");
        PendingQuoteRecord restored = PendingQuoteRecord.fromJson(original.toJson());
        assertEquals(160, restored.productName.length());
        assertTrue(restored.sameSignedSubmission(original.submission));
        assertThrows(IllegalArgumentException.class,
                () -> gramRecord("P".repeat(161), "500"));
    }

    @Test public void differentEventCannotMasqueradeAsSameRetry() throws Exception {
        PendingQuoteRecord original = gramRecord("Gold", "500");
        JSONObject changedEnvelope = new JSONObject(
                original.submission.signedEvent.envelope.toString());
        changedEnvelope.put("eventId", "evt_ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghij");
        QuoteSubmission changed = new QuoteSubmission(
                new SignedEvent(changedEnvelope, original.submission.signedEvent.signature),
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, "500", "500", "GM");
        assertFalse(original.sameSignedSubmission(changed));
    }

    private static PendingQuoteRecord gramRecord(String name, String grams) throws Exception {
        JSONObject attempt = QuoteEventFactory.attemptPayload(
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, grams);
        JSONObject envelope = QuoteEventFactory.envelope(
                attempt, EVENT_ID, DEVICE_ID, "vendor-1", "V001", 7L,
                1_756_015_740_000L);
        QuoteSubmission submission = new QuoteSubmission(
                new SignedEvent(envelope, "A".repeat(86)),
                ATTEMPT_ID, PRODUCT_KEY, SCRIP_CODE, grams, grams, "GM");
        return new PendingQuoteRecord(submission, name);
    }

    private static JSONObject legacyStored(String quantity, String legacyDisplaySize)
            throws Exception {
        JSONObject attempt = new JSONObject()
                .put("attemptId", ATTEMPT_ID)
                .put("status", AppConstants.QUOTE_STATUS_SUBMITTED)
                .put("mode", AppConstants.MODE_INTENT)
                .put("side", "BUY")
                .put("productKey", PRODUCT_KEY)
                .put("scripCode", SCRIP_CODE)
                .put("quantity", quantity);
        JSONObject envelope = QuoteEventFactory.envelope(
                attempt, EVENT_ID, DEVICE_ID, "vendor-1", "V001", 7L,
                1_756_015_740_000L);
        envelope.put("parserVersion", "ANDROID-1.4.1");
        envelope.put("extensionVersion", "ANDROID-1.4.1");
        return new JSONObject()
                .put("schemaVersion", 1)
                .put("envelope", envelope)
                .put("signature", "A".repeat(86))
                .put("productName", "Gold 995 Indian 1 KG")
                .put("lotSize", legacyDisplaySize);
    }
}
