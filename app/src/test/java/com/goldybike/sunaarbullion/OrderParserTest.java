package com.goldybike.sunaarbullion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.List;

public class OrderParserTest {
    @Test
    public void pendingRowHasOrderIdAndHighConfidence() {
        OrderCandidate candidate = OrderParser.parseRow(
                List.of("GOLD 995", "B", "50.00", "7,145.00", "ARH-42"),
                AppConstants.SOURCE_PENDING, 0, "2026-08-06T10:00:00Z");
        assertEquals("BUY", candidate.side);
        assertEquals("50", candidate.quantity);
        assertEquals("7145", candidate.price);
        assertEquals("ARH-42", candidate.orderId);
        assertEquals("HIGH", candidate.confidence);
        assertEquals(ArihantUrls.ORDERS_PATH, candidate.pagePath);
    }

    @Test
    public void marketRowIsAlwaysLowConfidence() {
        OrderCandidate candidate = OrderParser.parseRow(
                List.of("SILVER", "BUY", "2", "91000"),
                AppConstants.SOURCE_MARKET, 0, "2026-08-06T10:00:00Z");
        assertNull(candidate.orderId);
        assertEquals("LOW", candidate.confidence);
        assertEquals("TRADE", candidate.status);
    }

    @Test
    public void newestIndexCountsSellRowsBeforeBuy() {
        List<OrderCandidate> candidates = OrderParser.parseRows(List.of(
                List.of("GOLD", "SELL", "1", "10"),
                List.of("GOLD", "BUY", "1", "10")
        ), AppConstants.SOURCE_MARKET, "2026-08-06T10:00:00Z");
        assertEquals(1, candidates.size());
        assertEquals(1, candidates.get(0).ledgerIndex);
    }

    @Test
    public void invalidOrNonPositiveRowsAreRejected() {
        assertNull(OrderParser.parseRow(
                List.of("GOLD", "BUY", "0", "10"), AppConstants.SOURCE_MARKET, 0, "now"));
        assertNull(OrderParser.parseRow(
                List.of("GOLD", "UNKNOWN", "1", "10"), AppConstants.SOURCE_MARKET, 0, "now"));
    }
}
