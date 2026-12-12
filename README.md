# Sunaar Bullion (Android)

A native Android app for Sunaar's partner vendors. The vendor records a signed "purchase intent" (product + grams) with Sunaar first, then buys on the Arihant Spot website inside a locked, secure in-app browser. The app automatically reports every BUY attempt, error and confirmed order to Sunaar's collector as cryptographically signed events. **It never presses BUY itself and never places an order on its own.**

![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle-9.1-02303A?logo=gradle&logoColor=white)
![AndroidX WebKit](https://img.shields.io/badge/AndroidX%20WebKit-1.16-4285F4)
![WorkManager](https://img.shields.io/badge/WorkManager-2.10-4285F4)
![Version](https://img.shields.io/badge/app-1.5.0-gold)

---

## What problem it solves

Vendors buy bullion from Arihant Spot on Sunaar's behalf. Sunaar needs a trustworthy record of:

- **what** the vendor meant to buy and at what server rate, **before** they buy;
- **every** BUY attempt (including failed ones);
- which orders Arihant **actually confirmed**.

Typing this by hand is slow and easy to fake. This app captures it automatically from the vendor's own phone, signs each record with a key that never leaves the phone, and delivers it reliably even when the network is bad. The vendor still logs in and buys on Arihant normally.

## Features

| Feature | What it does |
| --- | --- |
| Vendor dropdown, no PIN | Loads the active vendor list from the collector. The vendor picks their name on every cold start. No vendor ID or PIN is typed. |
| Zero-touch device pairing | Sends the vendor ID, device ID and public signing key (`PAIR_DEVICE`). A new device enrolls to the selected active vendor and is then locked to that vendor. |
| Live product list | Fetches one consistent, fresh batch of products and server rates (`GET_LIVE_PRODUCTS`). |
| Signed purchase intent (quote) | Vendor picks a product and types whole grams (1 to 1,000,000). The app re-checks freshness (max 3 minutes old) and sends a signed `QUOTE_SUBMITTED` event. Arihant opens **only** after the collector replies `QUOTE_RECORDED` for that exact event. |
| Crash-safe Retry Save | The signed quote is saved encrypted before sending. If the network fails, **Retry Save** resends the very same event (same ID, same sequence), even after an app restart. |
| Locked Arihant browser | A WebView that only allows the Arihant HTTPS site, with debugging off, no file access and SSL errors cancelled. |
| BUY attempt capture | When the vendor taps BUY on Arihant, a signed `ATTEMPTED` event is queued with product, grams, quoted price and mode. |
| Error capture | If Arihant shows a rejection alert for that attempt, a signed `ERROR` event is queued (alert text cleaned, secret-like values redacted, max 160 characters). |
| Confirmed order capture | Only after Arihant's exact success alert **and** a matching newest BUY row on the correct ledger page (Pending → Orders page, Market → Trades page) is a confirmed-order event created. |
| Encrypted ordered outbox | Events wait in an AES-GCM encrypted queue and are sent strictly in order by WorkManager, with exponential back-off. An event is removed only when the collector acknowledges that exact event ID. |
| Rejected-event store | Events the collector permanently rejects are kept in an encrypted "attention" store for admin review. |
| Sign out cleans up | Sign out clears the Sunaar session and purges Arihant cookies from the WebView. |
| Screen protection | `FLAG_SECURE` blocks screenshots and screen recording. |
| Hinglish UI | Screen text is in simple Hindi/English for vendors. |

## How it works

```mermaid
flowchart LR
    V["Vendor"] --> APP["Sunaar Bullion app<br/>MainActivity"]
    APP -->|"LIST_VENDORS, PAIR_DEVICE,<br/>GET_LIVE_PRODUCTS"| AUTH["Collector auth webhook<br/>n8n"]
    APP -->|"signed QUOTE_SUBMITTED"| EVT["Collector events webhook<br/>n8n"]
    EVT -->|"QUOTE_RECORDED"| APP
    APP --> WV["Locked WebView<br/>Arihant website"]
    WV -->|"isolated-world script<br/>BUY click, alert, ledger row"| CAP["CaptureBridge +<br/>VerificationPolicy"]
    CAP --> OB["Encrypted outbox<br/>Android Keystore"]
    OB -->|"WorkManager, in order"| EVT
    AUTH --> GS["Google Sheet<br/>Vendors, Device Bindings, Live Rates"]
    EVT --> GS2["Google Sheet<br/>Vendor_Attempts"]
```

Step by step:

1. **Pick vendor.** On every cold start the app calls the collector's auth webhook with `LIST_VENDORS` and shows active vendor names in a dropdown. A still-valid saved session is reused only after the vendor confirms the matching name.
2. **Pair device.** The app creates a non-exportable P-256 key in Android Keystore (`SecureIdentity`). It sends `PAIR_DEVICE` with the selected vendor ID, the device ID and the public key (JWK). The collector returns a session token with a future expiry and the last sequence number. A device stays locked to its first vendor; revoked or mismatched devices see the collector's error.
3. **Load products.** With the token, the app sends `GET_LIVE_PRODUCTS` and gets one batch of products (opaque `productKey`, Arihant scrip code, name, latest price, quote time).
4. **Record the intent.** The vendor picks a product and enters whole grams. On Submit the app fetches the newest batch again, rejects mixed, future or older-than-3-minutes quotes, then signs a `SUNAAR_ANDROID_QUOTE` / `QUOTE_SUBMITTED` event (product key, scrip code, grams, unit `GM`). The event is saved encrypted **before** the first POST.
5. **Wait for the exact ACK.** Arihant stays closed until the collector returns `QUOTE_RECORDED` matching the same event, attempt, product, grams and unit. `PRODUCT_ROLLED` forces a fresh product list. The shown price is a server snapshot, not a locked price.
6. **Open Arihant.** The vendor taps **Open Arihant**. The site loads in the locked WebView and the vendor signs in to Arihant normally.
7. **Capture the BUY click.** A small script (`res/raw/arihant_capture.js`) runs in an **isolated JavaScript world** on the Arihant BUY page. It reads only the known BUY fields and posts a message to the app over an origin-checked channel (`addWebMessageListener`). The app creates a short-lived verification intent (3 minutes) and queues a signed `ARIHANT_ANDROID_BUY_ATTEMPT` / `ATTEMPTED` event.
8. **Capture errors.** `WebChromeClient.onJsAlert` sees Arihant's alert. A non-success alert for the active attempt queues a signed `ERROR` event with the same attempt ID.
9. **Confirm the order.** After the exact success alert, the app expects the right ledger page (Pending BUY → `Orders.htm`, Market BUY → `Trades.htm`). Only the newest matching BUY row is accepted (`OrderParser`, `VerificationPolicy`) and queued as a confirmed-order event (`ARIHANT_ANDROID_PENDING_DOM` with HIGH confidence, or `ARIHANT_ANDROID_TRADES_DOM` with LOW).
10. **Deliver reliably.** `DeliveryWorker` (WorkManager, needs network) sends outbox items in sequence order with a bearer token. `DeliveryPolicy` decides: exact `REPORTED` ACK or exact `EVENT_DUPLICATE` → remove; 401/403 → session expired; 409 conflict → re-pair; 400/404/413/422 → move to rejected store; anything else → retry later.

### Event signing

Each event envelope (schema version, event ID, device ID, vendor ID, sequence, source, times, versions, page path, trade or attempt data) is turned into canonical JSON (`CanonicalJson`), signed with SHA-256/ECDSA using the Keystore key, and the DER signature is converted to the 64-byte P1363 form (`EcdsaP1363`) so the collector can verify it with WebCrypto-style code. Every event carries a per-device increasing sequence number.

## Security boundaries

- Package `com.goldybike.sunaarbullion`, min SDK 24, target/compile SDK 36.
- No `addJavascriptInterface`. Script runs in a named isolated world via `WebViewCompat.addJavaScriptOnEvent`.
- If the phone's Android System WebView does not support isolated-world scripts, the app shows **Attention** and does not load Arihant. Update Android System WebView from the Play Store.
- HTTPS only: cleartext traffic is off (`network_security_config.xml`), SSL errors are cancelled, only the Arihant host is trusted in the WebView, and only the collector host is allowed for network calls (`NetworkClient`). Redirects are not followed.
- The app never reads Arihant passwords, OTPs, payment details, cookies or network bodies.
- Device token, sequence, session, pending quote, verification state, outbox and rejected events are encrypted with AES-GCM using an Android Keystore key (`SecurePreferences`). Corrupt secure state blocks tracking instead of silently resetting.
- Backups and device-to-device transfer are disabled (`allowBackup=false`, `data_extraction_rules.xml`).

## Tech stack

| Layer | Technology |
| --- | --- |
| Language | Java 17 (with core library desugaring) |
| UI | Android Views, AppCompat 1.7, Material Components 1.12 |
| Browser | Android WebView + AndroidX WebKit 1.16 (isolated world, web message listener) |
| Background work | AndroidX WorkManager 2.10 |
| Crypto | Android Keystore (P-256 ECDSA signing key, AES-GCM storage key) |
| Network | `HttpsURLConnection` with JSON bodies |
| Build | Android Gradle Plugin 9.0.1, Gradle 9.1 |
| Tests | JUnit 4 + `org.json` (local unit tests) |
| Backend it talks to | n8n collector + Google Sheets (lives in the `sunaar-bullion-extension` repo, folder `n8n/`) |

## Build and install

**Prerequisites:** JDK 17, Android SDK 36, Gradle 9.1 (no Gradle wrapper is committed), or simply Android Studio.

Option A — Android Studio: open this folder, let it sync, then run the `app` module on a phone.

Option B — command line (set `JAVA_HOME` and `ANDROID_HOME` to your own JDK 17 and Android SDK first):

```bash
gradle testDebugUnitTest lintDebug assemblePilot --console=plain
```

APK output:

```text
app/build/outputs/apk/pilot/app-pilot.apk
```

Build variants:

| Variant | Notes |
| --- | --- |
| `debug` | Normal debug build. |
| `release` | Minified and resource-shrunk. **Unsigned** unless you add your own signing config. |
| `pilot` | Same as `release` but signed with the local **debug** signing config, so it can be installed directly. To update an already installed pilot app you must build on the machine with the same debug keystore. |

Install the APK on the phone (allow "install unknown apps"), open **Sunaar Bullion**, pick the vendor name, and follow the screens.

## Configuration

There is no `.env` file. Settings are compile-time constants in `AppConstants.java`:

| Constant | Meaning |
| --- | --- |
| `APP_VERSION`, `PARSER_VERSION` | Version strings sent with every request/event. |
| `COLLECTOR_HOST` | The only host the app may call (the n8n collector). |
| `AUTH_ENDPOINT` | Webhook for `LIST_VENDORS`, `PAIR_DEVICE` and `GET_LIVE_PRODUCTS`. |
| `EVENT_ENDPOINT` | Webhook for signed quote, attempt and order events. |
| `ARIHANT_HOME`, `ARIHANT_ORDERS`, `ARIHANT_TRADES` | Arihant pages the WebView opens. |
| `MAX_QUOTE_GRAMS` | Largest gram quantity allowed (1,000,000). |
| `MAX_QUOTE_AGE_MS` | Oldest allowed live quote (3 minutes). |
| `VERIFICATION_WINDOW_MS` | How long a BUY attempt waits for a success alert and ledger row (3 minutes). |

Change the collector by editing `COLLECTOR_HOST` and rebuilding. Allowed Arihant hosts are in `ArihantUrls.java`.

## Tests

```bash
gradle testDebugUnitTest
```

Unit tests in `app/src/test/` cover: vendor list and pairing contract, collector-origin allowlist, live-product batch and quote-time rules, whole-gram limits and UI policy, exact quote envelopes and acknowledgements, idempotent same-event retry, pending quote store, session store, ledger row parsing, the confirmed-order verification policy, attempt/error reporting and alert cleaning, capture-script policy, delivery policy, canonical JSON, and 300 randomized P-256 DER-to-P1363 sign/verify conversions.

## Safe acceptance test

Do not place a real or dummy BUY just to test the software. First check:

- Active vendors load, pairing works, and the shown name matches.
- Products load; whole grams 1 to 1,000,000 are accepted and the receipt shows `Quantity: <value> GM`.
- With the network off or an unknown ACK, Arihant stays closed and **Retry Save** reuses the same event ID.
- Arihant opens only after the separate **Open Arihant** button.
- Arihant login and normal navigation work.
- Invalid or non-BUY ledger rows create no report.
- Offline events stay pending and later sync in order.

Watch the first real business BUY with an authorized operator and reconcile it against the Arihant ledger and the Google Sheet.

## Folder map

```text
.
├── build.gradle, settings.gradle, gradle.properties   # Gradle project setup
└── app/
    ├── build.gradle            # SDK levels, dependencies, release/pilot variants
    ├── proguard-rules.pro      # R8 keep rules (WorkManager database)
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # Internet permission, no backup, single activity
        │   ├── java/com/goldybike/sunaarbullion/
        │   │   ├── MainActivity.java        # All screens, WebView setup, capture callbacks
        │   │   ├── AppConstants.java        # Collector endpoints, Arihant URLs, limits
        │   │   ├── ArihantUrls.java         # Trusted Arihant host and page checks
        │   │   ├── NetworkClient.java       # HTTPS POST to the collector only
        │   │   ├── PairingClient.java, VendorContract.java, VendorOption.java, VendorSession.java  # Vendor list + pairing
        │   │   ├── LiveProductClient.java, LiveProductContract.java, LiveProduct.java, ProductIdentity.java  # Product batch
        │   │   ├── QuoteEventFactory.java, QuoteSubmissionClient.java, QuoteSubmission.java, QuoteReceipt.java  # Signed quote flow
        │   │   ├── PendingQuoteStore.java, PendingQuoteRecord.java  # Encrypted Retry Save state
        │   │   ├── CaptureBridge.java       # Receives messages from the page script
        │   │   ├── PurchaseIntent.java, VerificationPolicy.java, VerificationStateStore.java  # BUY attempt to confirmed order
        │   │   ├── OrderParser.java, OrderCandidate.java  # Reads allowlisted ledger cells
        │   │   ├── EventFactory.java, SignedEvent.java  # Builds and signs attempt/order events
        │   │   ├── OutboxStore.java, OutboxItem.java, RejectedEventStore.java  # Encrypted queues
        │   │   ├── DeliveryWorker.java, DeliveryScheduler.java, DeliveryPolicy.java  # Ordered background delivery
        │   │   ├── SecureIdentity.java, SecurePreferences.java, SessionStore.java  # Keystore key + encrypted storage
        │   │   └── CanonicalJson.java, EcdsaP1363.java, Base64Url.java, GramQuantity.java, ...  # Helpers
        │   └── res/
        │       ├── raw/arihant_capture.js   # Isolated-world page script for BUY/ledger pages
        │       ├── layout/activity_main.xml # Single screen layout
        │       ├── values/                  # Strings (Hinglish), colors, theme
        │       └── xml/                     # Network security + backup exclusion rules
        └── test/java/...                    # JUnit unit tests
```

## Good to know

- **Collector must be live first.** The app needs the n8n collector workflow (`n8n/` folder in the `sunaar-bullion-extension` repo) and its Google Sheet tabs (`Vendors`, `_Device_Bindings`, `Live_Rates`, `Vendor_Attempts`) before it can do anything.
- **Live_Rates is filled elsewhere.** The product list comes from the `Live_Rates` sheet tab. The process that fills it is not in this repo.
- **Anyone with the APK can enroll a new device** to any active vendor (zero-touch pairing). To stop a vendor, mark the vendor inactive in the sheet; to stop one device, set its binding row inactive.
- **Pending events belong to one vendor.** You cannot switch vendor until pending events are synced.
- **Reinstall = new identity.** A reinstall creates a new key and a new device ID.
- **The app only sees what happens inside it.** BUYs placed in another browser or app are not captured.
- **Shared design with the Chrome extension.** The `sunaar-bullion-extension` repo does the same BUY attempt capture on a desktop browser and talks to the same collector. Only the Android app has the "record purchase intent first" quote step.
