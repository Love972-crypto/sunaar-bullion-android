package com.goldybike.sunaarbullion;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

public final class VerificationPolicy {
    private static final long ERROR_RECOVERY_WINDOW_MS = 24L * 60L * 60L * 1000L;

    public interface Persistence {
        PurchaseIntent load();
        void save(PurchaseIntent intent);
        void clear();
    }

    private final Persistence persistence;
    private PurchaseIntent activeIntent;
    private boolean enqueueInFlight;

    public VerificationPolicy() {
        this(null);
    }

    public VerificationPolicy(Persistence persistence) {
        this.persistence = persistence;
        if (persistence != null) {
            PurchaseIntent restored = persistence.load();
            long nowMs = System.currentTimeMillis();
            boolean recoverableError = restored != null
                    && restored.errorCapturedAtMs > 0
                    && restored.errorCapturedAtMs + ERROR_RECOVERY_WINDOW_MS > nowMs
                    && restored.errorMessage != null
                    && !restored.errorMessage.isBlank();
            if (restored != null && (restored.expiresAtMs > nowMs || recoverableError)) {
                restored.restoredAfterProcessDeath = true;
                activeIntent = restored;
            } else if (restored != null) {
                persistence.clear();
            }
        }
    }

    public synchronized boolean recordBuyIntent(
            String pageUrl,
            String clientNonce,
            String mode,
            String symbol,
            String scripCode,
            String quantity,
            String quotedPrice,
            long nowMs
    ) {
        return recordBuyIntentAndGet(
                pageUrl, clientNonce, mode, symbol, scripCode, quantity, quotedPrice, nowMs) != null;
    }

    public synchronized PurchaseIntent recordBuyIntentAndGet(
            String pageUrl,
            String clientNonce,
            String mode,
            String symbol,
            String scripCode,
            String quantity,
            String quotedPrice,
            long nowMs
    ) {
        if (enqueueInFlight || activeIntent != null && activeIntent.expiresAtMs > nowMs) {
            return null;
        }
        if (!ArihantUrls.isBuyPage(pageUrl)) return null;
        if (!AppConstants.MODE_PENDING.equals(mode) && !AppConstants.MODE_MARKET.equals(mode)) {
            return null;
        }
        String normalizedMode = mode;
        String normalizedQuantity = TextNormalizer.decimal(quantity);
        if (!TextNormalizer.isPositiveDecimalAtMost(
                normalizedQuantity, AppConstants.MAX_ATTEMPT_QUANTITY)) {
            normalizedQuantity = "";
        }
        String normalizedQuotedPrice = TextNormalizer.decimal(quotedPrice);
        if (!TextNormalizer.isPositiveDecimalAtMost(
                normalizedQuotedPrice, AppConstants.MAX_ATTEMPT_QUOTED_PRICE)) {
            normalizedQuotedPrice = "";
        }
        String normalizedSymbol = TextNormalizer.clean(symbol, 80);
        String normalizedScripCode = TextNormalizer.clean(scripCode, 40);
        String nonce = TextNormalizer.clean(clientNonce, 80);
        if (nonce.isEmpty()) return null;
        PurchaseIntent nextIntent = new PurchaseIntent(
                "att_" + UUID.randomUUID(),
                nonce,
                normalizedMode,
                normalizedSymbol,
                normalizedScripCode,
                normalizedQuantity,
                normalizedQuotedPrice,
                nowMs,
                Instant.ofEpochMilli(nowMs).toString(),
                nowMs + AppConstants.VERIFICATION_WINDOW_MS
        );
        if (persistence != null) persistence.save(nextIntent);
        activeIntent = nextIntent;
        return nextIntent;
    }

    public synchronized boolean recordSuccessAlert(String pageUrl, String message, long nowMs) {
        if (enqueueInFlight || activeIntent == null || !ArihantUrls.isBuyPage(pageUrl)
                || activeIntent.expiresAtMs <= nowMs || !isExactSuccessAlert(message)) {
            return false;
        }
        long previousConfirmedAtMs = activeIntent.successConfirmedAtMs;
        String previousConfirmedAt = activeIntent.successConfirmedAt;
        activeIntent.successConfirmedAtMs = nowMs;
        activeIntent.successConfirmedAt = Instant.ofEpochMilli(nowMs).toString();
        try {
            if (persistence != null) persistence.save(activeIntent);
        } catch (RuntimeException error) {
            activeIntent.successConfirmedAtMs = previousConfirmedAtMs;
            activeIntent.successConfirmedAt = previousConfirmedAt;
            throw error;
        }
        return true;
    }

    public synchronized PurchaseIntent recordErrorAlert(String pageUrl, String message, long nowMs) {
        if (enqueueInFlight || activeIntent == null || !ArihantUrls.isBuyPage(pageUrl)
                || activeIntent.expiresAtMs <= nowMs || isExactSuccessAlert(message)
                || activeIntent.successConfirmedAtMs >= activeIntent.attemptedAtMs) {
            return null;
        }
        String sanitized = ArihantAlertSanitizer.sanitize(message);
        if (sanitized.isEmpty()) return null;
        String previousErrorMessage = activeIntent.errorMessage;
        long previousErrorCapturedAtMs = activeIntent.errorCapturedAtMs;
        activeIntent.errorMessage = sanitized;
        activeIntent.errorCapturedAtMs = nowMs;
        try {
            if (persistence != null) persistence.save(activeIntent);
        } catch (RuntimeException error) {
            activeIntent.errorMessage = previousErrorMessage;
            activeIntent.errorCapturedAtMs = previousErrorCapturedAtMs;
            throw error;
        }
        PurchaseIntent failedIntent = activeIntent;
        enqueueInFlight = true;
        return failedIntent;
    }

    public synchronized PurchaseIntent pendingErrorOutcome() {
        if (enqueueInFlight || activeIntent == null
                || activeIntent.errorCapturedAtMs <= 0
                || activeIntent.errorMessage == null
                || activeIntent.errorMessage.isBlank()) {
            return null;
        }
        enqueueInFlight = true;
        return activeIntent;
    }

    public synchronized PurchaseIntent pendingAttemptReport() {
        if (enqueueInFlight || activeIntent == null || activeIntent.attemptReported) return null;
        enqueueInFlight = true;
        return activeIntent;
    }

    public synchronized void acknowledgeAttemptReported(String intentId) {
        if (activeIntent == null || !activeIntent.id.equals(intentId)) return;
        boolean previous = activeIntent.attemptReported;
        activeIntent.attemptReported = true;
        enqueueInFlight = false;
        try {
            if (persistence != null) persistence.save(activeIntent);
        } catch (RuntimeException error) {
            activeIntent.attemptReported = previous;
            enqueueInFlight = true;
            throw error;
        }
    }

    public synchronized PurchaseIntent matchNewestCandidate(
            String ledgerUrl,
            String previousMainFramePath,
            String documentReferrerPath,
            OrderCandidate candidate,
            long nowMs
    ) {
        PurchaseIntent intent = activeIntent;
        if (enqueueInFlight || intent == null || candidate == null || intent.expiresAtMs <= nowMs
                || intent.successConfirmedAtMs < intent.attemptedAtMs
                || intent.successConfirmedAtMs > nowMs || candidate.ledgerIndex != 0
                || !"BUY".equals(candidate.side) || !ArihantUrls.isTrustedUrl(ledgerUrl)) {
            return null;
        }
        boolean cameFromBuy = ArihantUrls.pathEquals(previousMainFramePath, ArihantUrls.BUY_PATH)
                || ArihantUrls.pathEquals(documentReferrerPath, ArihantUrls.BUY_PATH);
        if (!cameFromBuy && !intent.restoredAfterProcessDeath) return null;

        String expectedSource = AppConstants.MODE_PENDING.equals(intent.mode)
                ? AppConstants.SOURCE_PENDING : AppConstants.SOURCE_MARKET;
        String expectedPath = AppConstants.MODE_PENDING.equals(intent.mode)
                ? ArihantUrls.ORDERS_PATH : ArihantUrls.TRADES_PATH;
        if (!expectedSource.equals(candidate.source)
                || !ArihantUrls.pathEquals(ArihantUrls.pathOf(ledgerUrl), expectedPath)
                || !intent.quantity.equals(TextNormalizer.decimal(candidate.quantity))) {
            return null;
        }

        if (!TextNormalizer.isPositiveDecimalAtMost(
                intent.quantity, AppConstants.MAX_ATTEMPT_QUANTITY)) return null;
        String expectedSymbol = TextNormalizer.symbolKey(
                intent.symbol.isEmpty() ? intent.scripCode : intent.symbol);
        String candidateSymbol = TextNormalizer.symbolKey(candidate.symbol);
        boolean symbolMatches = !expectedSymbol.isEmpty() && !candidateSymbol.isEmpty()
                && (expectedSymbol.contains(candidateSymbol) || candidateSymbol.contains(expectedSymbol));
        if (!symbolMatches) return null;

        if (AppConstants.MODE_PENDING.equals(intent.mode)) {
            if (candidate.orderId == null || candidate.orderId.isBlank()
                    || !"HIGH".equals(candidate.confidence)
                    || intent.quotedPrice.isEmpty()
                    || decimalDifference(intent.quotedPrice, candidate.price).compareTo(new BigDecimal("0.01")) > 0) {
                return null;
            }
        } else if (!"LOW".equals(candidate.confidence)) {
            return null;
        }

        enqueueInFlight = true;
        return intent;
    }

    public synchronized void acknowledgeEnqueued(String intentId) {
        if (activeIntent == null || !activeIntent.id.equals(intentId)) return;
        if (persistence != null) persistence.clear();
        activeIntent = null;
        enqueueInFlight = false;
    }

    public synchronized void releaseForRetry(String intentId) {
        if (activeIntent != null && activeIntent.id.equals(intentId)) enqueueInFlight = false;
    }

    public synchronized void blockAfterAttemptEnqueueFailure(String intentId) {
        if (activeIntent != null && activeIntent.id.equals(intentId)) enqueueInFlight = true;
    }

    public synchronized boolean hasConfirmedIntent(long nowMs) {
        return activeIntent != null && activeIntent.expiresAtMs > nowMs
                && activeIntent.successConfirmedAtMs >= activeIntent.attemptedAtMs;
    }

    public synchronized String restoredLedgerUrl(long nowMs) {
        if (activeIntent == null || !activeIntent.restoredAfterProcessDeath
                || activeIntent.expiresAtMs <= nowMs
                || activeIntent.successConfirmedAtMs < activeIntent.attemptedAtMs) return "";
        return AppConstants.MODE_PENDING.equals(activeIntent.mode)
                ? AppConstants.ARIHANT_ORDERS : AppConstants.ARIHANT_TRADES;
    }

    public synchronized void clear() {
        if (persistence != null) persistence.clear();
        activeIntent = null;
        enqueueInFlight = false;
    }

    public static boolean isExactSuccessAlert(String message) {
        return TextNormalizer.clean(message, 120).toLowerCase(Locale.ROOT)
                .equals("order placed successfully");
    }

    private static BigDecimal decimalDifference(String left, String right) {
        try {
            return new BigDecimal(TextNormalizer.decimal(left))
                    .subtract(new BigDecimal(TextNormalizer.decimal(right))).abs();
        } catch (NumberFormatException ignored) {
            return new BigDecimal("999999999999");
        }
    }
}
