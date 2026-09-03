package com.goldybike.sunaarbullion;

import org.json.JSONObject;

public final class QuoteSubmissionClient {
    private final NetworkClient networkClient = new NetworkClient();

    public QuoteReceipt submit(VendorSession session, QuoteSubmission submission)
            throws Exception {
        if (session == null || !session.isUsable()) {
            throw new SecurityException("Vendor session expired hai.");
        }
        NetworkClient.Response response = networkClient.post(
                AppConstants.EVENT_ENDPOINT,
                submission.signedEvent.requestBody(),
                session.token);
        JSONObject data = response.data;
        if (!response.isSuccessful()) {
            String message = TextNormalizer.clean(data.optString("message"), 180);
            if (isProductRolled(response.status, data)) {
                throw new ProductRolledException(message.isEmpty()
                        ? "Product contract roll ho gaya. Dobara select karein." : message);
            }
            QuoteHttpException.Kind kind = classifyHttpError(response.status);
            throw new QuoteHttpException(
                    kind,
                    response.status,
                    message.isEmpty() ? "Quote Sheet me record nahi hua." : message);
        }
        return parseReceipt(data, submission);
    }

    static boolean isProductRolled(int httpStatus, JSONObject data) {
        String code = ContractStrings.exact(data, "code", 80);
        if (code.isEmpty()) code = ContractStrings.exact(data, "error_code", 80);
        return httpStatus == 409 && "PRODUCT_ROLLED".equals(code);
    }

    static QuoteHttpException.Kind classifyHttpError(int status) {
        if (status == 401 || status == 403) return QuoteHttpException.Kind.AUTH;
        if (status == 429 || status >= 500 || status < 400) {
            return QuoteHttpException.Kind.RETRYABLE;
        }
        return QuoteHttpException.Kind.DEFINITIVE;
    }

    static QuoteReceipt parseReceipt(
            JSONObject data,
            QuoteSubmission submission
    ) {
        String status = ContractStrings.exact(data, "status", 40);
        String eventId = ContractStrings.exact(data, "eventId", 80);
        String attemptId = ContractStrings.exact(data, "attemptId", 80);
        String productKey = ContractStrings.exact(data, "productKey", 180);
        String productName = ContractStrings.exact(data, "productName", 160);
        String quantity = ContractStrings.exact(data, "quantity", 10);
        String quantityGrams = ContractStrings.exact(data, "quantityGrams", 10);
        String quantityUnit = ContractStrings.exact(data, "quantityUnit", 8);
        String quotedPrice = ContractNumbers.decimal(data, "quotedPrice");
        String quotedAt = ContractStrings.exact(data, "quotedAt", 60);
        String serverTime = ContractStrings.exact(data, "serverTime", 60);
        boolean duplicate = false;
        if (data.has("duplicate")) {
            Object rawDuplicate = data.opt("duplicate");
            if (!(rawDuplicate instanceof Boolean)) {
                throw new IllegalArgumentException("Collector ka exact quote ACK verify nahi hua.");
            }
            duplicate = (Boolean) rawDuplicate;
        }
        boolean legacySubmission = submission.isLegacyQuote();
        if (!AppConstants.QUOTE_STATUS_RECORDED.equals(status)
                || !submission.signedEvent.eventId().equals(eventId)
                || !submission.attemptId.equals(attemptId)
                || !submission.productKey.equals(productKey)
                || productName.isEmpty()
                || !submission.quantity.equals(quantity)
                || GramQuantity.normalizeWhole(quantityGrams).isEmpty()
                || !GramQuantity.UNIT.equals(quantityUnit)
                || (!legacySubmission && (!quantity.equals(quantityGrams)
                || !submission.quantityGrams.equals(quantityGrams)
                || !submission.quantityUnit.equals(quantityUnit)))
                || !TextNormalizer.isPositiveDecimalAtMost(
                quotedPrice, AppConstants.MAX_ATTEMPT_QUOTED_PRICE)) {
            throw new IllegalArgumentException("Collector ka exact quote ACK verify nahi hua.");
        }
        ServerTime.parse(quotedAt);
        ServerTime.parse(serverTime);
        boolean fresh = ServerTime.isFresh(quotedAt, serverTime);
        return new QuoteReceipt(
                eventId, attemptId, productKey, productName, quantity,
                quantityGrams, quantityUnit, quotedPrice,
                quotedAt, serverTime, duplicate, fresh);
    }
}
