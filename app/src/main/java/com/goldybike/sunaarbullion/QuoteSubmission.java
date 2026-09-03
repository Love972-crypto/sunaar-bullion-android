package com.goldybike.sunaarbullion;

final class QuoteSubmission {
    final SignedEvent signedEvent;
    final String attemptId;
    final String productKey;
    final String scripCode;
    final String quantity;
    final String quantityGrams;
    final String quantityUnit;

    QuoteSubmission(
            SignedEvent signedEvent,
            String attemptId,
            String productKey,
            String scripCode,
            String quantity,
            String quantityGrams,
            String quantityUnit
    ) {
        if (signedEvent == null
                || attemptId == null
                || productKey == null
                || scripCode == null
                || quantity == null
                || quantityGrams == null
                || quantityUnit == null
                || (quantityGrams.isEmpty() != quantityUnit.isEmpty())
                || (!quantityGrams.isEmpty()
                && (!quantity.equals(quantityGrams)
                || !GramQuantity.UNIT.equals(quantityUnit)))) {
            throw new IllegalArgumentException("Quote submission state invalid hai.");
        }
        this.signedEvent = signedEvent;
        this.attemptId = attemptId;
        this.productKey = productKey;
        this.scripCode = scripCode;
        this.quantity = quantity;
        this.quantityGrams = quantityGrams;
        this.quantityUnit = quantityUnit;
    }

    boolean matchesSelection(String selectedProductKey, String selectedScripCode, String grams) {
        return productKey.equals(selectedProductKey)
                && scripCode.equals(selectedScripCode)
                && quantity.equals(grams)
                && quantityGrams.equals(grams)
                && GramQuantity.UNIT.equals(quantityUnit);
    }

    boolean isLegacyQuote() {
        return quantityGrams.isEmpty() && quantityUnit.isEmpty();
    }
}
