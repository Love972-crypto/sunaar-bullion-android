package com.goldybike.sunaarbullion;

import android.net.Uri;
import android.webkit.WebView;

import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class CaptureBridge implements WebViewCompat.WebMessageListener {
    public interface Listener {
        String previousMainFramePath();
        void onIntentCaptured(PurchaseIntent intent);
        void onVerifiedOrder(PurchaseIntent intent, OrderCandidate candidate);
    }

    private static final int MAX_MESSAGE_LENGTH = 24_000;
    private final VerificationPolicy policy;
    private final Listener listener;

    public CaptureBridge(VerificationPolicy policy, Listener listener) {
        this.policy = policy;
        this.listener = listener;
    }

    @Override
    public void onPostMessage(
            WebView view,
            WebMessageCompat message,
            Uri sourceOrigin,
            boolean isMainFrame,
            JavaScriptReplyProxy replyProxy
    ) {
        if (!isMainFrame || !ArihantUrls.isTrustedOrigin(sourceOrigin)
                || message.getType() != WebMessageCompat.TYPE_STRING) return;
        String raw = message.getData();
        String currentUrl = view.getUrl();
        if (raw == null || raw.length() > MAX_MESSAGE_LENGTH || !ArihantUrls.isTrustedUrl(currentUrl)) return;
        Uri current = Uri.parse(currentUrl);
        if (!sourceOrigin.getScheme().equalsIgnoreCase(current.getScheme())
                || !sourceOrigin.getHost().equalsIgnoreCase(current.getHost())
                || normalizedPort(sourceOrigin) != normalizedPort(current)) return;

        try {
            JSONObject payload = new JSONObject(raw);
            if (payload.optInt("version", -1) != 1) return;
            String type = payload.optString("type");
            if ("BUY_INTENT".equals(type)) {
                handleIntent(currentUrl, payload);
            } else if ("LEDGER_ROWS".equals(type)) {
                handleRows(currentUrl, payload);
            }
        } catch (Exception ignored) {
            // Messages are untrusted input even on an allowlisted origin; malformed data is ignored.
        }
    }

    private void handleIntent(String currentUrl, JSONObject payload) {
        if (!ArihantUrls.isBuyPage(currentUrl)
                || !ArihantUrls.pathEquals(payload.optString("pagePath"), ArihantUrls.BUY_PATH)) return;
        PurchaseIntent intent = policy.recordBuyIntentAndGet(
                currentUrl,
                payload.optString("clientNonce"),
                payload.optString("mode"),
                payload.optString("symbol"),
                payload.optString("scripCode"),
                payload.optString("quantity"),
                payload.optString("quotedPrice"),
                System.currentTimeMillis());
        if (intent != null) listener.onIntentCaptured(intent);
    }

    private void handleRows(String currentUrl, JSONObject payload) {
        if (!ArihantUrls.isLedgerPage(currentUrl)) return;
        String source = payload.optString("source");
        String expectedSource = ArihantUrls.pathEquals(ArihantUrls.pathOf(currentUrl), ArihantUrls.ORDERS_PATH)
                ? AppConstants.SOURCE_PENDING : AppConstants.SOURCE_MARKET;
        String expectedPath = AppConstants.SOURCE_PENDING.equals(expectedSource)
                ? ArihantUrls.ORDERS_PATH : ArihantUrls.TRADES_PATH;
        if (!expectedSource.equals(source)
                || !ArihantUrls.pathEquals(payload.optString("pagePath"), expectedPath)) return;

        JSONArray rowsJson = payload.optJSONArray("rows");
        if (rowsJson == null || rowsJson.length() > 30) return;
        int maxCells = AppConstants.SOURCE_PENDING.equals(source) ? 5 : 4;
        List<List<String>> rows = new ArrayList<>();
        for (int rowIndex = 0; rowIndex < rowsJson.length(); rowIndex++) {
            JSONArray cellsJson = rowsJson.optJSONArray(rowIndex);
            if (cellsJson == null || cellsJson.length() > maxCells) return;
            List<String> cells = new ArrayList<>();
            for (int cellIndex = 0; cellIndex < cellsJson.length(); cellIndex++) {
                Object value = cellsJson.opt(cellIndex);
                if (!(value instanceof String)) return;
                cells.add(TextNormalizer.clean((String) value, 120));
            }
            rows.add(cells);
        }

        List<OrderCandidate> candidates = OrderParser.parseRows(rows, source, Instant.now().toString());
        for (OrderCandidate candidate : candidates) {
            PurchaseIntent intent = policy.matchNewestCandidate(
                    currentUrl,
                    listener.previousMainFramePath(),
                    TextNormalizer.clean(payload.optString("referrerPath"), 100),
                    candidate,
                    System.currentTimeMillis());
            if (intent != null) {
                listener.onVerifiedOrder(intent, candidate);
                return;
            }
        }
    }

    private static int normalizedPort(Uri uri) {
        return uri.getPort() == -1 ? 443 : uri.getPort();
    }
}
