package com.goldybike.sunaarbullion;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class OrderParser {
    private OrderParser() {}

    public static OrderCandidate parseRow(List<String> rawCells, String source, int ledgerIndex, String observedAt) {
        if (rawCells == null || rawCells.size() < 4 || !isAllowedSource(source)) return null;
        String symbol = TextNormalizer.clean(rawCells.get(0), 80);
        String side = TextNormalizer.side(rawCells.get(1));
        String quantity = TextNormalizer.decimal(rawCells.get(2));
        String price = TextNormalizer.decimal(rawCells.get(3));
        if (symbol.isEmpty() || !"BUY".equals(side) && !"SELL".equals(side)
                || !TextNormalizer.isPositiveDecimal(quantity) || !TextNormalizer.isPositiveDecimal(price)) {
            return null;
        }

        boolean pending = AppConstants.SOURCE_PENDING.equals(source);
        String orderId = pending && rawCells.size() > 4
                ? TextNormalizer.clean(rawCells.get(4), 100) : "";
        String fingerprint = String.join("|",
                TextNormalizer.symbolKey(symbol), side, quantity, price, orderId);
        return new OrderCandidate(
                source,
                orderId.isEmpty() ? null : orderId,
                symbol,
                side,
                quantity,
                price,
                pending ? "PENDING" : "TRADE",
                pending && !orderId.isEmpty() ? "HIGH" : "LOW",
                fingerprint,
                ledgerIndex,
                pending ? ArihantUrls.ORDERS_PATH : ArihantUrls.TRADES_PATH,
                observedAt == null ? Instant.now().toString() : observedAt
        );
    }

    public static List<OrderCandidate> parseRows(List<List<String>> rows, String source, String observedAt) {
        List<OrderCandidate> result = new ArrayList<>();
        Map<String, Integer> occurrences = new HashMap<>();
        int ledgerIndex = 0;
        for (List<String> row : rows == null ? List.<List<String>>of() : rows) {
            OrderCandidate parsed = parseRow(row, source, ledgerIndex, observedAt);
            if (parsed == null) continue;
            ledgerIndex += 1;
            if (!"BUY".equals(parsed.side)) continue;
            int occurrence = occurrences.getOrDefault(parsed.rowFingerprint, 0) + 1;
            occurrences.put(parsed.rowFingerprint, occurrence);
            result.add(new OrderCandidate(
                    parsed.source, parsed.orderId, parsed.symbol, parsed.side, parsed.quantity,
                    parsed.price, parsed.status, parsed.confidence,
                    parsed.rowFingerprint + "#" + occurrence, parsed.ledgerIndex,
                    parsed.pagePath, parsed.observedAt
            ));
        }
        return result;
    }

    public static boolean isAllowedSource(String source) {
        return AppConstants.SOURCE_PENDING.equals(source) || AppConstants.SOURCE_MARKET.equals(source);
    }
}
