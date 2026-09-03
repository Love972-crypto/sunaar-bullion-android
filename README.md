# Sunaar Bullion Android

Native Android vendor browser for automatic, cryptographically signed Arihant BUY reporting.

## What the app does

1. The app requests the active vendor directory from the existing auth webhook. The vendor selects
   their name from the dropdown on every cold app open; there is no Vendor ID or PIN entry. A
   still-valid session is reused only after the vendor confirms the matching name.
2. The selected immutable `vendor_id`, Android device ID, public signing JWK, and client version are
   sent to `PAIR_DEVICE`. On first use, the collector enrolls the unknown device for the selected
   active vendor. That device remains vendor-locked; a revoked or differently linked device shows
   the collector's real error and is never presented with a manual enrollment-code screen.
3. After pairing, the app requests one fresh, internally consistent live-rate batch with
   `GET_LIVE_PRODUCTS`. The vendor selects the opaque versioned product, sees its separate Arihant
   scrip code represented by the server data, and enters an exact whole-number **Quantity (GM)**
   from 1 to 1,000,000. The entered grams are independent of size text inside the product label;
   for example, 500 GM remains valid when a label contains `1KG`.
4. Submit re-fetches the newest batch, rejects a mixed/future/older-than-three-minutes quote, then
   signs `SUNAAR_ANDROID_QUOTE` / `QUOTE_SUBMITTED` with the opaque `productKey`, separate
   `scripCode`, exact grams in both `quantity` and `quantityGrams`, and `quantityUnit=GM`. Arihant
   stays closed until the collector returns an exact 2xx `QUOTE_RECORDED` acknowledgement for the
   same event, attempt, product, quantity, grams, and unit.
5. Before its first POST, the exact signed event is stored in AES-GCM encrypted pending state. A
   transport, retryable HTTP status, or unknown acknowledgement keeps it for **Retry Save**, even
   after an app/process restart; it never spends another sequence or creates another attempt ID.
   A legacy v1.4.1 pending event remains byte-for-byte unchanged and uses the backend compatibility
   acknowledgement path; it is never silently deleted or reinterpreted as grams. `PRODUCT_ROLLED`
   forces a fresh list and explicit re-selection. Only an acknowledged quote card enables a separate **Open
   Arihant** user action. The displayed price/timestamp are collector-resolved rate snapshots, not
   a locked or guaranteed execution price.
6. Arihant then opens inside the app's locked WebView. The vendor signs in to Arihant normally.
7. A validated BUY click creates a short-lived verification intent and immediately queues a
   separate signed `ARIHANT_ANDROID_BUY_ATTEMPT` / `ATTEMPTED` report with its unique attempt ID,
   product, grams, `quantityUnit=GM`, quoted price, mode, vendor, and native capture time. Arihant's
   numeric quantity is preserved exactly and is not multiplied by product-label text. Business values remain
   blank when Arihant has not populated them yet, so client-side validation failures are retained.
8. A non-success Arihant JavaScript alert for that active attempt queues a second signed `ERROR`
   outcome with the same attempt ID. Its alert text is control-character cleaned, secret-like
   values redacted, and capped at 160 characters.
9. The app observes Arihant's exact `order placed successfully` alert through
   `WebChromeClient.onJsAlert`.
10. Only the expected ledger is accepted: Pending BUY -> `Orders.htm`; Market BUY ->
   `Trades.htm`.
11. Only the newest matching BUY row is signed and queued as a separate confirmed-order event.
   Pending rows carry
   `ARIHANT_ANDROID_PENDING_DOM` / `HIGH`; market rows carry
   `ARIHANT_ANDROID_TRADES_DOM` / `LOW`.
12. The ordered encrypted outbox sends to the existing n8n collector and removes an event only
   after an exact event-ID acknowledgement. Rejected/conflicting reports remain in an encrypted
   attention store for admin investigation.

The app never presses BUY, creates a dummy financial order, or performs a real transaction.

## Security boundaries

- Package: `com.goldybike.sunaarbullion`
- Minimum Android: 7.0 / API 24
- Compile and target SDK: 36
- AndroidX WebKit: 1.16.0
- JavaScript executes in a named **isolated execution world** using
  `WebViewCompat.addJavaScriptOnEvent`.
- Native messaging uses origin-scoped `addWebMessageListener`, exact
  `https://www.arihantspot.in`, and main-frame + current-URL validation.
- There is no `addJavascriptInterface` and WebView debugging is disabled in every build.
- HTTPS-only navigation, cleartext disabled, SSL errors cancelled, mixed/file/content access off.
- The allowlisted DOM reader reads only the known BUY controls and first 4/5 ledger cells. Error
  reporting observes only the bounded JavaScript alert string; it does not inspect other fields.
- It never reads or stores Arihant passwords, OTPs, payment details, cookies, or Arihant network
  request/response bodies. Arihant cookies remain inside WebView and are purged on Sunaar sign-out.
- A non-exportable P-256 private key is generated in Android Keystore.
- The collector envelope is canonicalized, signed with SHA-256/ECDSA, and its DER signature is
  converted to the WebCrypto-compatible 64-byte P1363 form.
- Device token, sequence, selected vendor session, pending quote submission, short-lived
  verification state, outbox, and rejected-event store are AES-GCM encrypted with an Android
  Keystore key. No Sunaar PIN is requested or transmitted.
- Pairing is accepted only with a present, parseable, future `expires_at`. A stored session that
  cannot be decrypted or decoded blocks the app with secure-storage attention instead of being
  treated as a fresh signed-out state.
- Corrupt/unreadable secure state fails closed and blocks BUY tracking instead of resetting a
  sequence or pretending a queue is empty.
- `FLAG_SECURE` blocks screenshots and screen recording while the app is open.

The isolated-world WebView feature must be supported by the phone's current Android System
WebView. If it is unavailable, the app shows **Attention**, does not load Arihant, and never claims
tracking is active. Update Android System WebView from Play Store before use.

## Build and test

Open this directory in Android Studio, or use JDK 17, Gradle 9.1, and Android SDK 36:

```powershell
$env:JAVA_HOME='C:\Users\lovrpreet singh\AppData\Local\Programs\Microsoft\jdk-17.0.10.7-hotspot'
$env:ANDROID_HOME='C:\Users\lovrpreet singh\AppData\Local\Android\Sdk'
& 'C:\Users\lovrpreet singh\AppData\Local\Gradle\distributions\gradle-9.1.0\bin\gradle.bat' testDebugUnitTest lintDebug assemblePilot --console=plain
```

APK output:

`app/build/outputs/apk/pilot/app-pilot.apk`

The `pilot` variant is minified, non-debuggable, and signed with the existing pilot signing
configuration so it can update the currently deployed pilot app. The production `release` variant
remains unsigned unless a separate production signing configuration is supplied.

Unit tests cover the dynamic no-credential vendor-list/zero-touch pairing contract, same-batch live-product and
RFC3339 quote-time rules, whole-gram bounds, exact quote envelopes/acknowledgements, idempotent
same-event retry, row parsing, the unchanged three-signal confirmed-order policy, attempt/error
schema and sanitization, legacy-pending compatibility, crash/retry intent lifecycle, canonical JSON, and 300 randomized P-256
DER-to-P1363 sign/verify conversions.

## Safe acceptance test

Do not place a real or dummy BUY merely to test software. First validate:

- Active vendors load, the selected vendor pairs, and the stored/displayed name matches.
- Fresh products load without a client-inferred minimum; exact whole grams from 1 to 1,000,000 are
  accepted and the receipt displays `Quantity: <value> GM`.
- Network/unknown-ACK leaves Arihant closed and Retry Save reuses the same event ID.
- A verified quote card carries the snapshot disclaimer; Arihant opens only after its separate
  button is tapped.
- Arihant login and normal page navigation work.
- Invalid/non-BUY ledger rows produce no report.
- Network-offline state keeps a signed item pending and later retries in order.
- n8n test fixtures validate both Android sources without executing an Arihant transaction.

The first genuine business BUY should be monitored by an authorized operator and reconciled with
the Arihant ledger and Google Sheet.
