(() => {
  'use strict';

  const bridge = globalThis.SunaarNative;
  if (!bridge || typeof bridge.postMessage !== 'function') return;

  const path = String(location.pathname || '').toLowerCase();
  const BUY_PATH = '/www/buysell.htm';
  const ORDERS_PATH = '/www/orders.htm';
  const TRADES_PATH = '/www/trades.htm';
  const BUY_LOCK_MS = 180000;
  let buyLocked = false;
  let buyUnlockTimer = 0;
  let scanTimer = 0;

  const clean = (value, maxLength) => String(value == null ? '' : value)
    .replace(/[\u0000-\u001f\u007f]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, maxLength);

  const fieldValue = (selector) => {
    const element = document.querySelector(selector);
    if (!element) return '';
    return clean('value' in element ? element.value : element.textContent, 100);
  };

  const post = (payload) => {
    try {
      const encoded = JSON.stringify({ version: 1, ...payload });
      if (encoded.length > 24000) return false;
      bridge.postMessage(encoded);
      return true;
    } catch (_) {
      // The native layer remains fail-closed if a page value is malformed.
      return false;
    }
  };

  const safeReferrerPath = () => {
    try {
      const referrer = new URL(document.referrer);
      if (referrer.protocol !== 'https:' || referrer.hostname !== 'www.arihantspot.in') return '';
      return clean(referrer.pathname, 100);
    } catch (_) {
      return '';
    }
  };

  const captureIntent = (mode) => {
    const pending = mode === 'PENDING';
    return post({
      type: 'BUY_INTENT',
      clientNonce: typeof crypto.randomUUID === 'function'
        ? crypto.randomUUID()
        : `${Date.now()}-${Math.random().toString(16).slice(2)}`,
      mode,
      symbol: fieldValue('.buy_sell_label') || fieldValue('#ScripCode'),
      scripCode: fieldValue('#ScripCode'),
      quantity: fieldValue(pending ? '#select-native-pendingorder' : '#select-native-marketorder'),
      quotedPrice: fieldValue(pending ? '#pendingPriceText' : '#marketAskPrice'),
      pagePath: location.pathname,
      attemptedAt: new Date().toISOString(),
    });
  };

  const blockClick = (event) => {
    event.preventDefault();
    event.stopImmediatePropagation();
  };

  const handleBuyClick = (event) => {
    const target = event.target instanceof Element
      ? event.target.closest('#marketBuyButton, #pendingBuyButton')
      : null;
    if (!target) return;
    if (buyLocked) {
      blockClick(event);
      return;
    }
    buyLocked = true;
    clearTimeout(buyUnlockTimer);
    buyUnlockTimer = setTimeout(() => {
      buyLocked = false;
    }, BUY_LOCK_MS);
    const mode = target.id === 'pendingBuyButton' ? 'PENDING' : 'MARKET';
    if (!captureIntent(mode)) {
      clearTimeout(buyUnlockTimer);
      buyLocked = false;
      blockClick(event);
    }
  };

  const scanLedger = () => {
    const pending = path === ORDERS_PATH;
    const table = document.querySelector('#gvData');
    if (!table) return;
    const safeCellCount = pending ? 5 : 4;
    const rows = Array.from(table.querySelectorAll('tr')).slice(0, 30).map((row) =>
      Array.from(row.cells || []).slice(0, safeCellCount)
        .map((cell) => clean(cell.textContent, 120))
    );
    post({
      type: 'LEDGER_ROWS',
      source: pending ? 'ARIHANT_ANDROID_PENDING_DOM' : 'ARIHANT_ANDROID_TRADES_DOM',
      pagePath: location.pathname,
      referrerPath: safeReferrerPath(),
      observedAt: new Date().toISOString(),
      rows,
    });
  };

  const scheduleScan = () => {
    clearTimeout(scanTimer);
    scanTimer = setTimeout(scanLedger, 250);
  };

  if (path === BUY_PATH) {
    document.addEventListener('click', handleBuyClick, { capture: true });
  } else if (path === ORDERS_PATH || path === TRADES_PATH) {
    scanLedger();
    const table = document.querySelector('#gvData');
    if (table) {
      new MutationObserver(scheduleScan).observe(table, { childList: true, subtree: true });
    } else {
      const observer = new MutationObserver(() => {
        const discovered = document.querySelector('#gvData');
        if (!discovered) return;
        observer.disconnect();
        new MutationObserver(scheduleScan).observe(discovered, { childList: true, subtree: true });
        scanLedger();
      });
      observer.observe(document.documentElement, { childList: true, subtree: true });
    }
  }
})();
