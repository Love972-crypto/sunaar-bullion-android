package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VerificationPolicyTest {
    private static final String BUY_URL = "https://www.arihantspot.in/www/BuySell.htm";
    private static final String ORDERS_URL = "https://www.arihantspot.in/www/Orders.htm";

    @Test
    public void requiresIntentExactSuccessExpectedLedgerAndNewestRow() {
        long now = 1_800_000_000_000L;
        VerificationPolicy policy = new VerificationPolicy();
        assertTrue(policy.recordBuyIntent(
                BUY_URL, "nonce-1", "PENDING", "GOLD 995", "GOLD995", "50", "7145", now));
        OrderCandidate candidate = pendingCandidate(0);
        assertNull(policy.matchNewestCandidate(
                ORDERS_URL, ArihantUrls.BUY_PATH, ArihantUrls.BUY_PATH, candidate, now + 100));
        assertFalse(policy.recordSuccessAlert(BUY_URL, "Order failed", now + 200));
        assertTrue(policy.recordSuccessAlert(BUY_URL, "  ORDER   PLACED SUCCESSFULLY ", now + 300));
        assertNotNull(policy.matchNewestCandidate(
                ORDERS_URL, ArihantUrls.BUY_PATH, "", candidate, now + 400));
    }

    @Test
    public void failedEnqueueCanReleaseAndRetryBeforeExplicitAck() {
        long now = 1_800_000_000_000L;
        VerificationPolicy policy = new VerificationPolicy();
        policy.recordBuyIntent(BUY_URL, "nonce-2", "PENDING", "GOLD", "", "1", "10", now);
        policy.recordSuccessAlert(BUY_URL, "order placed successfully", now + 10);
        OrderCandidate candidate = pendingCandidate(0, "GOLD", "1", "10");
        PurchaseIntent first = policy.matchNewestCandidate(
                ORDERS_URL, ArihantUrls.BUY_PATH, "", candidate, now + 20);
        assertNotNull(first);
        assertFalse(policy.recordBuyIntent(
                BUY_URL, "new-order", "MARKET", "SILVER", "", "1", "20", now + 20));
        assertNull(policy.matchNewestCandidate(
                ORDERS_URL, ArihantUrls.BUY_PATH, "", candidate, now + 21));
        policy.releaseForRetry(first.id);
        PurchaseIntent retried = policy.matchNewestCandidate(
                ORDERS_URL, ArihantUrls.BUY_PATH, "", candidate, now + 22);
        assertNotNull(retried);
        policy.acknowledgeEnqueued(retried.id);
        assertNull(policy.matchNewestCandidate(
                ORDERS_URL, ArihantUrls.BUY_PATH, "", candidate, now + 23));
    }

    @Test
    public void restoredConfirmedIntentExposesAndAcceptsExpectedLedger() {
        long now = System.currentTimeMillis();
        FakePersistence persistence = new FakePersistence();
        VerificationPolicy firstProcess = new VerificationPolicy(persistence);
        firstProcess.recordBuyIntent(BUY_URL, "nonce-3", "PENDING", "GOLD", "", "1", "10", now);
        firstProcess.recordSuccessAlert(BUY_URL, "order placed successfully", now + 10);

        VerificationPolicy restored = new VerificationPolicy(persistence);
        assertEquals(AppConstants.ARIHANT_ORDERS, restored.restoredLedgerUrl(now + 20));
        assertNotNull(restored.matchNewestCandidate(
                ORDERS_URL, "", "", pendingCandidate(0, "GOLD", "1", "10"), now + 30));
    }

    @Test
    public void rejectsUnknownModeAndNonNewestCandidate() {
        long now = 1_800_000_000_000L;
        VerificationPolicy policy = new VerificationPolicy();
        assertFalse(policy.recordBuyIntent(BUY_URL, "nonce", "OTHER", "GOLD", "", "1", "10", now));
        assertTrue(policy.recordBuyIntent(BUY_URL, "nonce", "PENDING", "GOLD", "", "1", "10", now));
        assertTrue(policy.recordSuccessAlert(BUY_URL, "order placed successfully", now + 1));
        assertNull(policy.matchNewestCandidate(
                ORDERS_URL, ArihantUrls.BUY_PATH, "", pendingCandidate(1), now + 2));
    }

    @Test
    public void returnsUniqueAttemptAndConsumesOnlyNonSuccessAlertAsError() {
        long now = 1_800_000_000_000L;
        FakePersistence persistence = new FakePersistence();
        VerificationPolicy policy = new VerificationPolicy(persistence);
        PurchaseIntent intent = policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-error", "MARKET", "SILVER", "SILVER", "3", "90", now);

        assertNotNull(intent);
        assertTrue(intent.id.matches("^att_[A-Za-z0-9_-]{8,80}$"));
        assertNull(policy.recordErrorAlert(
                BUY_URL, "order placed successfully", now + 1));
        PurchaseIntent failed = policy.recordErrorAlert(
                BUY_URL, "Insufficient balance", now + 2);
        assertNotNull(failed);
        assertEquals(intent.id, failed.id);
        assertNotNull(persistence.saved);
        assertNull(policy.recordErrorAlert(BUY_URL, "duplicate error", now + 3));
        policy.acknowledgeEnqueued(failed.id);
        assertNull(persistence.saved);
        assertFalse(policy.hasConfirmedIntent(now + 4));
        assertNull(policy.matchNewestCandidate(
                "https://www.arihantspot.in/www/Trades.htm",
                ArihantUrls.BUY_PATH, "", pendingCandidate(0), now + 5));
    }

    @Test
    public void capturesValidationFailureAttemptWithUnavailableNumbers() {
        long now = 1_800_000_000_000L;
        VerificationPolicy policy = new VerificationPolicy();
        PurchaseIntent intent = policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-empty", "PENDING", "GOLD", "GOLD", "", "", now);

        assertNotNull(intent);
        assertEquals("", intent.quantity);
        assertEquals("", intent.quotedPrice);
        PurchaseIntent failed = policy.recordErrorAlert(BUY_URL, "Quantity is required", now + 1);
        assertNotNull(failed);
        policy.acknowledgeEnqueued(failed.id);
    }

    @Test
    public void pendingErrorSurvivesProcessRestartUntilDurablyAcknowledged() {
        long now = System.currentTimeMillis();
        FakePersistence persistence = new FakePersistence();
        VerificationPolicy firstProcess = new VerificationPolicy(persistence);
        PurchaseIntent intent = firstProcess.recordBuyIntentAndGet(
                BUY_URL, "nonce-recover", "MARKET", "GOLD", "GOLD", "1", "10", now);

        PurchaseIntent failed = firstProcess.recordErrorAlert(
                BUY_URL, "Verification code 654321", now + 1);
        assertNotNull(failed);
        assertEquals(ArihantAlertSanitizer.GENERIC_BUY_ERROR, failed.errorMessage);
        assertEquals(now + 1, failed.errorCapturedAtMs);

        VerificationPolicy restored = new VerificationPolicy(persistence);
        PurchaseIntent recovered = restored.pendingErrorOutcome();
        assertNotNull(recovered);
        assertEquals(intent.id, recovered.id);
        assertEquals(ArihantAlertSanitizer.GENERIC_BUY_ERROR, recovered.errorMessage);
        assertNull(restored.pendingErrorOutcome());

        restored.acknowledgeEnqueued(recovered.id);
        assertNull(persistence.saved);
    }

    @Test
    public void pendingAttemptReportSurvivesProcessRestartUntilOutboxed() {
        long now = System.currentTimeMillis();
        FakePersistence persistence = new FakePersistence();
        VerificationPolicy firstProcess = new VerificationPolicy(persistence);
        PurchaseIntent intent = firstProcess.recordBuyIntentAndGet(
                BUY_URL, "nonce-attempt-recover", "MARKET", "GOLD", "GOLD", "1", "10", now);

        VerificationPolicy restored = new VerificationPolicy(persistence);
        PurchaseIntent pending = restored.pendingAttemptReport();
        assertNotNull(pending);
        assertEquals(intent.id, pending.id);
        assertNull(restored.pendingAttemptReport());

        restored.acknowledgeAttemptReported(pending.id);
        VerificationPolicy afterAck = new VerificationPolicy(persistence);
        assertNull(afterAck.pendingAttemptReport());
    }

    @Test
    public void serializesOverlappingAttemptsSoAlertsCannotMoveToSecondClick() {
        long now = 1_800_000_000_000L;
        VerificationPolicy policy = new VerificationPolicy();
        PurchaseIntent first = policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-first", "MARKET", "GOLD", "GOLD", "1", "10", now);

        assertNotNull(first);
        assertNull(policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-second", "MARKET", "SILVER", "SILVER", "2", "20", now + 1));
        PurchaseIntent failed = policy.recordErrorAlert(BUY_URL, "First request failed", now + 2);
        assertNotNull(failed);
        assertEquals(first.id, failed.id);
        policy.acknowledgeEnqueued(failed.id);
        assertNotNull(policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-second", "MARKET", "SILVER", "SILVER", "2", "20", now + 3));
    }

    @Test
    public void incompleteAttemptCanBeReportedButCannotBecomeConfirmedOrder() {
        long now = 1_800_000_000_000L;
        VerificationPolicy policy = new VerificationPolicy();
        PurchaseIntent intent = policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-incomplete", "MARKET", "", "", "3", "90", now);

        assertNotNull(intent);
        assertTrue(policy.recordSuccessAlert(BUY_URL, "order placed successfully", now + 1));
        assertNull(policy.matchNewestCandidate(
                "https://www.arihantspot.in/www/Trades.htm", ArihantUrls.BUY_PATH, "",
                marketCandidate("GOLD", "3", "90"), now + 2));
    }

    @Test
    public void failedAttemptOutboxWriteBlocksLaterConfirmation() {
        long now = 1_800_000_000_000L;
        VerificationPolicy policy = new VerificationPolicy();
        PurchaseIntent intent = policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-queue", "PENDING", "GOLD", "GOLD", "1", "10", now);

        assertNotNull(intent);
        policy.blockAfterAttemptEnqueueFailure(intent.id);
        assertFalse(policy.recordSuccessAlert(BUY_URL, "order placed successfully", now + 1));
        assertNull(policy.recordBuyIntentAndGet(
                BUY_URL, "nonce-next", "MARKET", "SILVER", "SILVER", "1", "20", now + 2));
    }

    private static OrderCandidate pendingCandidate(int index) {
        return pendingCandidate(index, "GOLD 995", "50", "7145");
    }

    private static OrderCandidate pendingCandidate(int index, String symbol, String quantity, String price) {
        return new OrderCandidate(
                AppConstants.SOURCE_PENDING, "ARH-42", symbol, "BUY", quantity, price,
                "PENDING", "HIGH", "fp#1", index, ArihantUrls.ORDERS_PATH,
                "2026-08-06T10:00:00Z");
    }

    private static OrderCandidate marketCandidate(String symbol, String quantity, String price) {
        return new OrderCandidate(
                AppConstants.SOURCE_MARKET, null, symbol, "BUY", quantity, price,
                "TRADE", "LOW", "fp#market", 0, ArihantUrls.TRADES_PATH,
                "2026-08-06T10:00:00Z");
    }

    private static final class FakePersistence implements VerificationPolicy.Persistence {
        PurchaseIntent saved;

        @Override public PurchaseIntent load() { return saved; }
        @Override public void save(PurchaseIntent intent) { saved = intent; }
        @Override public void clear() { saved = null; }
    }
}
