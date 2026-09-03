package com.goldybike.sunaarbullion;

import org.json.JSONObject;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

final class PendingQuoteRecord {
    private static final Set<String> ENVELOPE_KEYS = new HashSet<>(Arrays.asList(
            "schemaVersion", "eventId", "deviceId", "vendorId", "vendorCode", "sequence",
            "source", "capturedAt", "attemptedAt", "parserVersion", "extensionVersion",
            "pagePath", "attempt"));
    private static final Set<String> GRAM_ATTEMPT_KEYS = new HashSet<>(Arrays.asList(
            "attemptId", "status", "mode", "side", "productKey", "scripCode",
            "quantity", "quantityGrams", "quantityUnit"));
    private static final Set<String> LEGACY_ATTEMPT_KEYS = new HashSet<>(Arrays.asList(
            "attemptId", "status", "mode", "side", "productKey", "scripCode", "quantity"));
    private static final Set<String> GRAM_STORED_KEYS = new HashSet<>(Arrays.asList(
            "schemaVersion", "envelope", "signature", "productName"));
    private static final Set<String> LEGACY_STORED_KEYS = new HashSet<>(Arrays.asList(
            "schemaVersion", "envelope", "signature", "productName", "lotSize"));

    final QuoteSubmission submission;
    final String productName;
    private final int storedSchemaVersion;
    private final String legacyLotSize;

    PendingQuoteRecord(QuoteSubmission submission, String productName) {
        this(submission, productName, 2, "");
        if (submission == null || submission.isLegacyQuote()) {
            throw new IllegalArgumentException("New pending quote grams me hona chahiye.");
        }
    }

    private PendingQuoteRecord(
            QuoteSubmission submission,
            String productName,
            int storedSchemaVersion,
            String legacyLotSize
    ) {
        this.submission = submission;
        this.productName = TextNormalizer.clean(productName, 160);
        this.storedSchemaVersion = storedSchemaVersion;
        this.legacyLotSize = TextNormalizer.clean(legacyLotSize, 40);
        if (productName == null
                || !productName.equals(this.productName)
                || this.productName.isEmpty()
                || (storedSchemaVersion != 1 && storedSchemaVersion != 2)
                || (storedSchemaVersion == 1 && this.legacyLotSize.isEmpty())
                || (storedSchemaVersion == 2 && !this.legacyLotSize.isEmpty())) {
            throw new IllegalArgumentException("Pending quote display data invalid hai.");
        }
    }

    String vendorId() {
        return ContractStrings.exact(submission.signedEvent.envelope, "vendorId", 80);
    }

    boolean sameSignedSubmission(QuoteSubmission other) {
        return other != null
                && submission.signedEvent.signature.equals(other.signedEvent.signature)
                && CanonicalJson.encode(submission.signedEvent.envelope)
                .equals(CanonicalJson.encode(other.signedEvent.envelope));
    }

    JSONObject toJson() throws Exception {
        JSONObject stored = new JSONObject()
                .put("schemaVersion", storedSchemaVersion)
                .put("envelope", new JSONObject(submission.signedEvent.envelope.toString()))
                .put("signature", submission.signedEvent.signature)
                .put("productName", productName);
        if (storedSchemaVersion == 1) stored.put("lotSize", legacyLotSize);
        return stored;
    }

    static PendingQuoteRecord fromJson(JSONObject stored) throws Exception {
        long schemaVersion = exactInteger(stored.opt("schemaVersion"));
        boolean legacy = schemaVersion == 1;
        Set<String> storedKeys = legacy ? LEGACY_STORED_KEYS : GRAM_STORED_KEYS;
        if ((schemaVersion != 1 && schemaVersion != 2)
                || !hasExactKeys(stored, storedKeys)) {
            throw new IllegalArgumentException("Pending quote schema invalid hai.");
        }
        JSONObject envelope = stored.optJSONObject("envelope");
        if (envelope == null || !hasExactKeys(envelope, ENVELOPE_KEYS)) {
            throw new IllegalArgumentException("Pending quote envelope invalid hai.");
        }
        JSONObject attempt = envelope.optJSONObject("attempt");
        Set<String> attemptKeys = legacy ? LEGACY_ATTEMPT_KEYS : GRAM_ATTEMPT_KEYS;
        if (attempt == null || !hasExactKeys(attempt, attemptKeys)) {
            throw new IllegalArgumentException("Pending quote attempt invalid hai.");
        }
        String signature = ContractStrings.exact(stored, "signature", 180);
        String attemptId = ContractStrings.exact(attempt, "attemptId", 80);
        String productKey = ContractStrings.exact(attempt, "productKey", 180);
        String scripCode = ContractStrings.exact(attempt, "scripCode", 80);
        String quantity = ContractStrings.exact(attempt, "quantity", 10);
        String quantityGrams = legacy ? ""
                : ContractStrings.exact(attempt, "quantityGrams", 10);
        String quantityUnit = legacy ? ""
                : ContractStrings.exact(attempt, "quantityUnit", 8);
        String capturedAt = ContractStrings.exact(envelope, "capturedAt", 60);
        String attemptedAt = ContractStrings.exact(envelope, "attemptedAt", 60);
        String eventId = ContractStrings.exact(envelope, "eventId", 80);
        String deviceId = ContractStrings.exact(envelope, "deviceId", 80);
        String vendorId = ContractStrings.exact(envelope, "vendorId", 80);
        String vendorCode = ContractStrings.exact(envelope, "vendorCode", 80);
        String source = ContractStrings.exact(envelope, "source", 60);
        String parserVersion = ContractStrings.exact(envelope, "parserVersion", 40);
        String extensionVersion = ContractStrings.exact(envelope, "extensionVersion", 40);
        String pagePath = ContractStrings.exact(envelope, "pagePath", 100);
        String status = ContractStrings.exact(attempt, "status", 40);
        String mode = ContractStrings.exact(attempt, "mode", 20);
        String side = ContractStrings.exact(attempt, "side", 10);
        if (!signature.matches("[A-Za-z0-9_-]{86}")
                || !attemptId.matches("att_[A-Za-z0-9_-]{8,80}")
                || !ProductIdentity.isValid(productKey, scripCode)
                || (legacy && (!quantity.matches("[1-9]\\d{0,3}")
                || Integer.parseInt(quantity) > 1000))
                || (!legacy && (GramQuantity.normalizeWhole(quantity).isEmpty()
                || !quantity.equals(quantityGrams)
                || !GramQuantity.UNIT.equals(quantityUnit)))
                || exactInteger(envelope.opt("schemaVersion")) != 1
                || !eventId.matches("evt_[A-Za-z0-9_-]{36}")
                || !deviceId.matches("dev_[A-Za-z0-9_-]{24}")
                || vendorId.isEmpty()
                || vendorCode.isEmpty()
                || exactInteger(envelope.opt("sequence")) < 1
                || !AppConstants.SOURCE_QUOTE.equals(source)
                || !parserVersion.matches("ANDROID-\\d+\\.\\d+\\.\\d+")
                || !parserVersion.equals(extensionVersion)
                || !AppConstants.NATIVE_INTENT_PATH.equals(pagePath)
                || !capturedAt.equals(attemptedAt)
                || !AppConstants.QUOTE_STATUS_SUBMITTED.equals(status)
                || !AppConstants.MODE_INTENT.equals(mode)
                || !"BUY".equals(side)) {
            throw new IllegalArgumentException("Pending quote contract invalid hai.");
        }
        ServerTime.parse(capturedAt);
        SignedEvent signedEvent = new SignedEvent(new JSONObject(envelope.toString()), signature);
        QuoteSubmission submission = new QuoteSubmission(
                signedEvent, attemptId, productKey, scripCode,
                quantity, quantityGrams, quantityUnit);
        return new PendingQuoteRecord(
                submission,
                ContractStrings.exact(stored, "productName", 160),
                (int) schemaVersion,
                legacy ? ContractStrings.exact(stored, "lotSize", 40) : "");
    }

    private static boolean hasExactKeys(JSONObject object, Set<String> expected) {
        Set<String> actual = new HashSet<>();
        object.keys().forEachRemaining(actual::add);
        return actual.equals(expected);
    }

    private static long exactInteger(Object value) {
        if (!(value instanceof Byte)
                && !(value instanceof Short)
                && !(value instanceof Integer)
                && !(value instanceof Long)
                && !(value instanceof BigInteger)) return -1;
        try {
            BigInteger parsed = new BigInteger(String.valueOf(value));
            if (parsed.signum() < 0 || parsed.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0) {
                return -1;
            }
            return parsed.longValue();
        } catch (NumberFormatException error) {
            return -1;
        }
    }
}
