package com.goldybike.sunaarbullion;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JsResult;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.webkit.JavaScriptExecutionWorld;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends AppCompatActivity implements CaptureBridge.Listener {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private VerificationPolicy verificationPolicy;
    private final android.os.Handler statusHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    private View loginPanel;
    private View intentPanel;
    private View browserPanel;
    private TextInputLayout vendorLayout;
    private AutoCompleteTextView vendorInput;
    private MaterialButton loginButton;
    private MaterialButton retryVendorsButton;
    private ProgressBar loginProgress;
    private TextView loginError;
    private TextView headerStatus;
    private TextView vendorName;
    private TextView trackingStatus;
    private TextInputLayout productLayout;
    private TextInputLayout quantityLayout;
    private AutoCompleteTextView productInput;
    private EditText quantityInput;
    private MaterialButton retryProductsButton;
    private MaterialButton intentSubmitButton;
    private ProgressBar intentProgress;
    private TextView intentError;
    private TextView intentVendorName;
    private View quotePanel;
    private TextView quoteStatusTitle;
    private TextView quoteProduct;
    private TextView quoteQuantity;
    private TextView quotePrice;
    private TextView quoteTimestamp;
    private MaterialButton intentOpenArihantButton;
    private ProgressBar pageProgress;
    private WebView webView;
    private SessionStore sessionStore;
    private OutboxStore outboxStore;
    private PendingQuoteStore pendingQuoteStore;
    private String previousVerificationPath = "";
    private String currentMainFramePath = "";
    private boolean secureCaptureReady;
    private boolean secureStorageHealthy = true;
    private boolean attentionDialogShown;
    private boolean browserPurgeInProgress;
    private boolean vendorListLoading;
    private boolean productListLoading;
    private boolean quoteSubmitting;
    private boolean quoteAcked;
    private boolean restoringPendingQuote;
    private VendorOption selectedVendor;
    private LiveProduct selectedProduct;
    private VendorSession activeIntentSession;
    private QuoteSubmission pendingQuoteSubmission;
    private String productNotice = "";

    private final Runnable statusPoll = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) return;
            refreshSyncStatus();
            statusHandler.postDelayed(this, 2_000);
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setContentView(R.layout.activity_main);
        bindViews();
        sessionStore = new SessionStore(this);
        outboxStore = new OutboxStore(this);
        pendingQuoteStore = new PendingQuoteStore(this);
        VendorSession session = null;
        try {
            verificationPolicy = new VerificationPolicy(new VerificationStateStore(this));
            session = sessionStore.get();
            pendingQuoteStore.get();
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            verificationPolicy = new VerificationPolicy();
        }
        configureActions();
        if (secureStorageHealthy) {
            recoverPendingAttemptReport();
            recoverPendingErrorOutcome();
        }
        if (!secureStorageHealthy) showStorageAttention();
        else if (session != null && session.isUsable()) showLogin();
        else purgeBrowserData(this::showLogin);
        statusHandler.post(statusPoll);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (browserPanel.getVisibility() == View.VISIBLE && webView.canGoBack()) webView.goBack();
                else if (browserPanel.getVisibility() == View.VISIBLE && activeIntentSession != null) {
                    showIntentForm(activeIntentSession);
                } else if (browserPanel.getVisibility() == View.VISIBLE) confirmSignOut();
                else if (intentPanel.getVisibility() == View.VISIBLE && quoteSubmitting) {
                    Toast.makeText(MainActivity.this,
                            "Quote save response ka wait karein", Toast.LENGTH_SHORT).show();
                } else if (intentPanel.getVisibility() == View.VISIBLE) showLogin();
                else finish();
            }
        });
    }

    private void bindViews() {
        loginPanel = findViewById(R.id.loginPanel);
        intentPanel = findViewById(R.id.intentPanel);
        browserPanel = findViewById(R.id.browserPanel);
        vendorLayout = findViewById(R.id.vendorLayout);
        vendorInput = findViewById(R.id.vendorInput);
        loginButton = findViewById(R.id.loginButton);
        retryVendorsButton = findViewById(R.id.retryVendorsButton);
        loginProgress = findViewById(R.id.loginProgress);
        loginError = findViewById(R.id.loginError);
        headerStatus = findViewById(R.id.headerStatus);
        vendorName = findViewById(R.id.vendorName);
        trackingStatus = findViewById(R.id.trackingStatus);
        productLayout = findViewById(R.id.productLayout);
        quantityLayout = findViewById(R.id.quantityLayout);
        productInput = findViewById(R.id.productInput);
        quantityInput = findViewById(R.id.quantityInput);
        retryProductsButton = findViewById(R.id.retryProductsButton);
        intentSubmitButton = findViewById(R.id.intentSubmitButton);
        intentProgress = findViewById(R.id.intentProgress);
        intentError = findViewById(R.id.intentError);
        intentVendorName = findViewById(R.id.intentVendorName);
        quotePanel = findViewById(R.id.quotePanel);
        quoteStatusTitle = findViewById(R.id.quoteStatusTitle);
        quoteProduct = findViewById(R.id.quoteProduct);
        quoteQuantity = findViewById(R.id.quoteQuantity);
        quotePrice = findViewById(R.id.quotePrice);
        quoteTimestamp = findViewById(R.id.quoteTimestamp);
        intentOpenArihantButton = findViewById(R.id.intentOpenArihantButton);
        pageProgress = findViewById(R.id.pageProgress);
        webView = findViewById(R.id.arihantWebView);
    }

    private void configureActions() {
        loginButton.setOnClickListener(view -> pairSelectedVendor());
        retryVendorsButton.setOnClickListener(view -> loadVendors());
        vendorInput.setOnItemClickListener((parent, view, position, id) -> {
            Object item = parent.getItemAtPosition(position);
            selectedVendor = item instanceof VendorOption ? (VendorOption) item : null;
            vendorLayout.setError(selectedVendor == null ? "Vendor dobara select karein" : null);
            loginError.setVisibility(View.GONE);
            loginButton.setEnabled(selectedVendor != null && !vendorListLoading);
        });
        productInput.setOnItemClickListener((parent, view, position, id) -> {
            invalidatePendingQuote();
            Object item = parent.getItemAtPosition(position);
            selectedProduct = item instanceof LiveProduct ? (LiveProduct) item : null;
            productLayout.setError(selectedProduct == null ? "Product dobara select karein" : null);
            intentError.setVisibility(View.GONE);
            updateQuoteSubmitEnabled();
        });
        retryProductsButton.setOnClickListener(view -> loadProducts());
        intentSubmitButton.setOnClickListener(view -> submitQuoteIntent());
        quantityInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                submitQuoteIntent();
                return true;
            }
            return false;
        });
        quantityInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (!quoteSubmitting && !restoringPendingQuote) invalidatePendingQuote();
                updateQuoteSubmitEnabled();
            }
            @Override public void afterTextChanged(Editable editable) {}
        });
        intentOpenArihantButton.setOnClickListener(view -> openArihantAfterQuote());
        findViewById(R.id.changeVendorButton).setOnClickListener(view -> {
            if (!quoteSubmitting) showLogin();
        });
        findViewById(R.id.intentLogoutButton).setOnClickListener(view -> {
            if (!quoteSubmitting) confirmSignOut();
        });
        findViewById(R.id.homeButton).setOnClickListener(view -> {
            if (secureCaptureReady) webView.loadUrl(AppConstants.ARIHANT_HOME);
        });
        findViewById(R.id.backButton).setOnClickListener(view -> {
            if (webView.canGoBack()) webView.goBack();
        });
        findViewById(R.id.reloadButton).setOnClickListener(view -> webView.reload());
        findViewById(R.id.syncButton).setOnClickListener(view -> {
            DeliveryScheduler.enqueue(this);
            Toast.makeText(this, "Secure sync requested", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.logoutButton).setOnClickListener(view -> confirmSignOut());
    }

    private void pairSelectedVendor() {
        vendorLayout.setError(null);
        loginError.setVisibility(View.GONE);
        VendorOption vendor = selectedVendor;
        if (vendor == null) {
            vendorLayout.setError("List se vendor select karein");
            return;
        }
        setPairingBusy(true);
        executor.execute(() -> {
            try {
                PendingQuoteRecord pendingRecord = pendingQuoteStore.get();
                if (pendingRecord != null
                        && !pendingRecord.vendorId().equals(vendor.vendorId)) {
                    throw new IllegalArgumentException(
                            "Pending quote ke liye wahi vendor select karein.");
                }
                VendorSession existing = sessionStore.get();
                VendorSession session = existing != null
                        && existing.isUsable()
                        && existing.vendorId.equals(vendor.vendorId)
                        ? refreshVendorName(existing, vendor.vendorName)
                        : new PairingClient(this).pair(vendor);
                runOnUiThread(() -> {
                    setPairingBusy(false);
                    try {
                        verificationPolicy = new VerificationPolicy(new VerificationStateStore(this));
                        secureStorageHealthy = true;
                        DeliveryScheduler.enqueue(this);
                        showIntentForm(session);
                    } catch (IllegalStateException storageError) {
                        secureStorageHealthy = false;
                        showStorageAttention();
                    }
                });
            } catch (Exception error) {
                String message = TextNormalizer.clean(error.getMessage(), 180);
                runOnUiThread(() -> {
                    setPairingBusy(false);
                    if (error instanceof IllegalStateException) {
                        secureStorageHealthy = false;
                        showStorageAttention();
                        return;
                    }
                    loginError.setText(message.isEmpty() ? "Vendor pair nahi hua." : message);
                    loginError.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private VendorSession refreshVendorName(VendorSession session, String currentVendorName)
            throws Exception {
        if (session.vendorName.equals(currentVendorName)) return session;
        VendorSession refreshed = new VendorSession(
                session.token,
                session.vendorId,
                session.vendorCode,
                currentVendorName,
                session.mobileMasked,
                session.expiresAt,
                session.expired);
        if (!refreshed.isUsable()) {
            throw new IllegalArgumentException("Vendor details verify nahi hui.");
        }
        sessionStore.save(refreshed);
        return refreshed;
    }

    private void setPairingBusy(boolean busy) {
        loginButton.setEnabled(!busy && selectedVendor != null);
        vendorInput.setEnabled(!busy);
        retryVendorsButton.setEnabled(!busy);
        loginButton.setText(busy ? "Pairing securely..." : getString(R.string.continue_securely));
        loginProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void loadVendors() {
        if (vendorListLoading || !secureStorageHealthy) return;
        vendorListLoading = true;
        selectedVendor = null;
        vendorInput.setText("", false);
        vendorInput.setEnabled(false);
        vendorLayout.setError(null);
        loginError.setVisibility(View.GONE);
        retryVendorsButton.setVisibility(View.GONE);
        loginButton.setEnabled(false);
        loginButton.setText("Loading vendors...");
        loginProgress.setVisibility(View.VISIBLE);
        headerStatus.setText("Loading");
        executor.execute(() -> {
            try {
                java.util.List<VendorOption> vendors = new PairingClient(this).listVendors();
                PendingQuoteRecord pendingRecord = pendingQuoteStore.get();
                VendorSession currentSession = sessionStore.get();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    vendorListLoading = false;
                    if (!secureStorageHealthy) {
                        showStorageAttention();
                        return;
                    }
                    ArrayAdapter<VendorOption> adapter = new ArrayAdapter<>(
                            this,
                            android.R.layout.simple_dropdown_item_1line,
                            vendors);
                    vendorInput.setAdapter(adapter);
                    vendorInput.setEnabled(true);
                    loginButton.setText(R.string.continue_securely);
                    loginProgress.setVisibility(View.GONE);
                    headerStatus.setText("Select vendor");
                    selectedVendor = null;
                    String preferredVendorId = pendingRecord != null
                            ? pendingRecord.vendorId()
                            : currentSession != null && currentSession.isUsable()
                            ? currentSession.vendorId : "";
                    if (!preferredVendorId.isEmpty()) {
                        for (VendorOption option : vendors) {
                            if (preferredVendorId.equals(option.vendorId)) {
                                selectedVendor = option;
                                vendorInput.setText(option.toString(), false);
                                break;
                            }
                        }
                    }
                    loginButton.setEnabled(selectedVendor != null);
                    if (pendingRecord != null && selectedVendor == null) {
                        loginError.setText(
                                "Pending quote ka vendor active list me nahi hai. Admin se contact karein.");
                        loginError.setVisibility(View.VISIBLE);
                        headerStatus.setText("Pending quote blocked");
                    } else if (pendingRecord != null) {
                        loginError.setText("Pending quote save confirm karne ke liye isi vendor se Continue karein.");
                        loginError.setVisibility(View.VISIBLE);
                        headerStatus.setText("Pending quote");
                    }
                });
            } catch (Exception error) {
                String message = TextNormalizer.clean(error.getMessage(), 180);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    vendorListLoading = false;
                    if (error instanceof IllegalStateException) {
                        secureStorageHealthy = false;
                        showStorageAttention();
                        return;
                    }
                    if (!secureStorageHealthy) {
                        showStorageAttention();
                        return;
                    }
                    vendorInput.setAdapter(null);
                    vendorInput.setEnabled(false);
                    loginButton.setText(R.string.continue_securely);
                    loginButton.setEnabled(false);
                    loginProgress.setVisibility(View.GONE);
                    retryVendorsButton.setVisibility(View.VISIBLE);
                    loginError.setText(message.isEmpty() ? "Vendor list load nahi hui." : message);
                    loginError.setVisibility(View.VISIBLE);
                    headerStatus.setText("Retry");
                });
            }
        });
    }

    private void showLogin() {
        browserPanel.setVisibility(View.GONE);
        intentPanel.setVisibility(View.GONE);
        loginPanel.setVisibility(View.VISIBLE);
        activeIntentSession = null;
        resetQuoteState();
        if (!secureStorageHealthy) {
            showStorageAttention();
            return;
        }
        loadVendors();
    }

    private void showIntentForm(VendorSession session) {
        if (!secureStorageHealthy) {
            showStorageAttention();
            return;
        }
        if (session == null || !session.isUsable()) {
            showLogin();
            loginError.setText("Session expired. Vendor dobara select karein.");
            loginError.setVisibility(View.VISIBLE);
            return;
        }
        activeIntentSession = session;
        loginPanel.setVisibility(View.GONE);
        browserPanel.setVisibility(View.GONE);
        intentPanel.setVisibility(View.VISIBLE);
        intentVendorName.setText(session.vendorName);
        headerStatus.setText("Purchase intent");
        resetQuoteState();
        try {
            PendingQuoteRecord pendingRecord = pendingQuoteStore.get();
            if (pendingRecord != null) {
                if (!pendingRecord.vendorId().equals(session.vendorId)) {
                    showLogin();
                    loginError.setText("Pending quote ke liye wahi vendor select karein.");
                    loginError.setVisibility(View.VISIBLE);
                    return;
                }
                showPendingQuoteRetry(pendingRecord);
                return;
            }
            loadProducts();
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            showStorageAttention();
        }
    }

    private void showPendingQuoteRetry(PendingQuoteRecord record) {
        restoringPendingQuote = true;
        try {
            LiveProduct pendingProduct = new LiveProduct(
                    record.submission.productKey,
                    record.submission.scripCode,
                    record.productName,
                    "",
                    "");
            selectedProduct = pendingProduct;
            productInput.setAdapter(new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    java.util.Collections.singletonList(pendingProduct)));
            productInput.setText(pendingProduct.toString(), false);
            quantityInput.setText(record.submission.isLegacyQuote()
                    ? "" : record.submission.quantityGrams);
            pendingQuoteSubmission = record.submission;
        } finally {
            restoringPendingQuote = false;
        }
        productInput.setEnabled(false);
        quantityInput.setEnabled(false);
        retryProductsButton.setVisibility(View.GONE);
        intentProgress.setVisibility(View.GONE);
        quotePanel.setVisibility(View.GONE);
        showIntentError(record.submission.isLegacyQuote()
                ? "Pichla secure save purane app se pending hai. Retry Save usi signed Event ID ko bina badle dobara verify karega."
                : "Pichla save confirm nahi hua. Retry Save wahi secure Event ID dobara bhejega.");
        headerStatus.setText("Pending quote save");
        updateQuoteSubmitEnabled();
    }

    private void resetQuoteState() {
        productListLoading = false;
        quoteSubmitting = false;
        quoteAcked = false;
        selectedProduct = null;
        pendingQuoteSubmission = null;
        productNotice = "";
        if (productInput == null) return;
        productInput.setAdapter(null);
        productInput.setText("", false);
        productInput.setEnabled(false);
        productLayout.setError(null);
        quantityInput.setText("");
        quantityInput.setEnabled(false);
        quantityLayout.setError(null);
        retryProductsButton.setVisibility(View.GONE);
        intentProgress.setVisibility(View.GONE);
        intentError.setVisibility(View.GONE);
        quotePanel.setVisibility(View.GONE);
        intentOpenArihantButton.setEnabled(false);
        intentSubmitButton.setText(R.string.submit_quote);
        intentSubmitButton.setEnabled(false);
    }

    private void loadProducts() {
        if (productListLoading || quoteSubmitting || !secureStorageHealthy) return;
        VendorSession expectedSession = activeIntentSession;
        if (expectedSession == null || !expectedSession.isUsable()) {
            showLogin();
            loginError.setText("Session expired. Vendor dobara select karein.");
            loginError.setVisibility(View.VISIBLE);
            return;
        }
        try {
            PendingQuoteRecord storedPending = pendingQuoteStore.get();
            if (storedPending != null) {
                if (!storedPending.vendorId().equals(expectedSession.vendorId)) {
                    showLogin();
                    loginError.setText("Pending quote ke liye wahi vendor select karein.");
                    loginError.setVisibility(View.VISIBLE);
                } else {
                    showPendingQuoteRetry(storedPending);
                }
                return;
            }
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            showStorageAttention();
            return;
        }
        productListLoading = true;
        invalidatePendingQuote();
        selectedProduct = null;
        productInput.setAdapter(null);
        productInput.setText("", false);
        productInput.setEnabled(false);
        productLayout.setError(null);
        retryProductsButton.setVisibility(View.GONE);
        intentError.setVisibility(View.GONE);
        intentProgress.setVisibility(View.VISIBLE);
        intentSubmitButton.setEnabled(false);
        headerStatus.setText("Loading rates");
        executor.execute(() -> {
            try {
                VendorSession current = sessionStore.get();
                if (!sameSession(expectedSession, current)) {
                    throw new SecurityException("Vendor session changed hai.");
                }
                List<LiveProduct> products = new LiveProductClient().fetch(current);
                runOnUiThread(() -> {
                    productListLoading = false;
                    if (!intentSessionStillVisible(expectedSession)) return;
                    ArrayAdapter<LiveProduct> adapter = new ArrayAdapter<>(
                            this,
                            android.R.layout.simple_dropdown_item_1line,
                            products);
                    productInput.setAdapter(adapter);
                    productInput.setEnabled(true);
                    quantityInput.setEnabled(true);
                    retryProductsButton.setVisibility(View.GONE);
                    intentProgress.setVisibility(View.GONE);
                    headerStatus.setText("Select product");
                    if (!productNotice.isEmpty()) {
                        showIntentError(productNotice);
                        productNotice = "";
                    }
                    updateQuoteSubmitEnabled();
                });
            } catch (Exception error) {
                String message = TextNormalizer.clean(error.getMessage(), 180);
                runOnUiThread(() -> {
                    productListLoading = false;
                    if (!intentSessionStillVisible(expectedSession)) return;
                    intentProgress.setVisibility(View.GONE);
                    if (error instanceof IllegalStateException) {
                        secureStorageHealthy = false;
                        showStorageAttention();
                        return;
                    }
                    if (error instanceof SecurityException) {
                        try {
                            if (error instanceof CollectorAuthenticationException) {
                                sessionStore.clear();
                            }
                            purgeBrowserData(() -> {
                                showLogin();
                                loginError.setText(message.isEmpty()
                                        ? "Session expired. Vendor dobara select karein." : message);
                                loginError.setVisibility(View.VISIBLE);
                            });
                        } catch (IllegalStateException storageError) {
                            secureStorageHealthy = false;
                            showStorageAttention();
                        }
                        return;
                    }
                    productInput.setEnabled(false);
                    quantityInput.setEnabled(false);
                    retryProductsButton.setVisibility(View.VISIBLE);
                    showIntentError(message.isEmpty()
                            ? "Latest live products load nahi hue." : message);
                    headerStatus.setText("Retry rates");
                });
            }
        });
    }

    private void submitQuoteIntent() {
        if (quoteSubmitting || productListLoading || quoteAcked || !secureStorageHealthy) return;
        productLayout.setError(null);
        quantityLayout.setError(null);
        intentError.setVisibility(View.GONE);
        LiveProduct product = selectedProduct;
        String quantity = normalizedQuoteQuantity();
        QuoteSubmission retrySubmission = pendingQuoteSubmission;
        if (product == null) {
            productLayout.setError("List se product select karein");
            return;
        }
        if (retrySubmission == null && quantity.isEmpty()) {
            quantityLayout.setError("Quantity (GM) whole number 1-1000000 bharein");
            return;
        }
        VendorSession expectedSession = activeIntentSession;
        if (expectedSession == null || !expectedSession.isUsable()) {
            showLogin();
            loginError.setText("Session expired. Vendor dobara select karein.");
            loginError.setVisibility(View.VISIBLE);
            return;
        }

        setQuoteSubmitting(true);
        QuoteSubmission exactRetry = retrySubmission;
        executor.execute(() -> {
            QuoteSubmission submission = exactRetry;
            try {
                VendorSession current;
                try {
                    current = sessionStore.get();
                } catch (IllegalStateException storageError) {
                    throw new SecureQuoteStateException(storageError);
                }
                if (!sameSession(expectedSession, current)) {
                    throw new SecurityException("Vendor session changed hai.");
                }
                if (submission == null) {
                    List<LiveProduct> currentProducts = new LiveProductClient().fetch(current);
                    LiveProduct currentProduct;
                    try {
                        currentProduct = LiveProductContract.findByKey(
                                currentProducts, product.productKey);
                    } catch (IllegalArgumentException rolled) {
                        throw new ProductRolledException(
                                "Product contract change hua. Product dobara select karein.");
                    }
                    try {
                        submission = new QuoteEventFactory(this).create(
                                currentProduct.productKey,
                                currentProduct.scripCode,
                                quantity,
                                System.currentTimeMillis());
                        pendingQuoteStore.saveIfAbsentOrSame(new PendingQuoteRecord(
                                submission, currentProduct.productName));
                    } catch (IllegalArgumentException validationError) {
                        throw validationError;
                    } catch (Exception storageOrSigningError) {
                        throw new SecureQuoteStateException(storageOrSigningError);
                    }
                } else {
                    try {
                        pendingQuoteStore.requireSame(submission);
                    } catch (IllegalStateException storageError) {
                        throw new SecureQuoteStateException(storageError);
                    }
                }
                QuoteReceipt receipt = new QuoteSubmissionClient().submit(
                        current, submission);
                try {
                    pendingQuoteStore.clearExpected(submission.signedEvent.eventId());
                } catch (IllegalStateException storageError) {
                    throw new SecureQuoteStateException(storageError);
                }
                runOnUiThread(() -> showQuoteReceipt(expectedSession, receipt));
            } catch (Exception error) {
                QuoteSubmission uncertainSubmission = submission;
                Exception classifiedError = error;
                if (submission != null && shouldClearPending(error)) {
                    try {
                        pendingQuoteStore.clearExpected(submission.signedEvent.eventId());
                        if (isAuthenticationFailure(error)) sessionStore.clear();
                    } catch (IllegalStateException clearError) {
                        classifiedError = new SecureQuoteStateException(clearError);
                    }
                }
                String message = TextNormalizer.clean(error.getMessage(), 180);
                Exception finalError = classifiedError;
                runOnUiThread(() -> handleQuoteFailure(
                        expectedSession, finalError, message, uncertainSubmission));
            }
        });
    }

    private static boolean shouldClearPending(Exception error) {
        if (error instanceof ProductRolledException) return true;
        return error instanceof QuoteHttpException
                && (((QuoteHttpException) error).kind == QuoteHttpException.Kind.AUTH
                || ((QuoteHttpException) error).kind == QuoteHttpException.Kind.DEFINITIVE);
    }

    private static boolean isAuthenticationFailure(Exception error) {
        return error instanceof QuoteHttpException
                && ((QuoteHttpException) error).kind == QuoteHttpException.Kind.AUTH;
    }

    private void showQuoteReceipt(VendorSession expectedSession, QuoteReceipt receipt) {
        if (!intentSessionStillVisible(expectedSession)) return;
        pendingQuoteSubmission = null;
        quoteAcked = receipt.fresh;
        setQuoteSubmitting(false);
        productInput.setEnabled(false);
        quantityInput.setEnabled(false);
        retryProductsButton.setEnabled(false);
        intentSubmitButton.setEnabled(false);
        quoteStatusTitle.setText(receipt.fresh
                ? R.string.quote_recorded : R.string.old_quote_recorded);
        quoteProduct.setText(receipt.productName);
        quoteQuantity.setText("Quantity: " + receipt.quantityGrams + " "
                + receipt.quantityUnit);
        quotePrice.setText("Sell rate snapshot: " + receipt.quotedPrice);
        quoteTimestamp.setText("Quote time: " + ServerTime.formatIst(receipt.quotedAt));
        quotePanel.setVisibility(View.VISIBLE);
        intentOpenArihantButton.setVisibility(receipt.fresh ? View.VISIBLE : View.GONE);
        intentOpenArihantButton.setEnabled(receipt.fresh);
        if (receipt.fresh) {
            headerStatus.setText("Quote recorded");
        } else {
            selectedProduct = null;
            retryProductsButton.setEnabled(true);
            retryProductsButton.setVisibility(View.VISIBLE);
            showIntentError(
                    "Old quote Sheet me recorded hai. Arihant band rahega; fresh rate reload karke product dobara select karein.");
            headerStatus.setText("Fresh quote required");
        }
    }

    private void handleQuoteFailure(
            VendorSession expectedSession,
            Exception error,
            String message,
            QuoteSubmission uncertainSubmission
    ) {
        if (!intentSessionStillVisible(expectedSession)) return;
        if (error instanceof SecureQuoteStateException) {
            setQuoteSubmitting(false);
            secureStorageHealthy = false;
            showStorageAttention();
            return;
        }
        if (error instanceof SecurityException) {
            setQuoteSubmitting(false);
            try {
                if (error instanceof CollectorAuthenticationException) sessionStore.clear();
                purgeBrowserData(() -> {
                    showLogin();
                    loginError.setText(message.isEmpty()
                            ? "Session expired. Vendor dobara select karein." : message);
                    loginError.setVisibility(View.VISIBLE);
                });
            } catch (IllegalStateException storageError) {
                secureStorageHealthy = false;
                showStorageAttention();
            }
            return;
        }
        if (error instanceof ProductRolledException) {
            pendingQuoteSubmission = null;
            setQuoteSubmitting(false);
            productNotice = message.isEmpty()
                    ? "Product contract change hua. Product dobara select karein." : message;
            loadProducts();
            return;
        }
        if (error instanceof QuoteHttpException) {
            QuoteHttpException httpError = (QuoteHttpException) error;
            if (httpError.kind == QuoteHttpException.Kind.AUTH) {
                pendingQuoteSubmission = null;
                setQuoteSubmitting(false);
                purgeBrowserData(() -> {
                    showLogin();
                    loginError.setText("Vendor session repair required. Vendor dobara select karein.");
                    loginError.setVisibility(View.VISIBLE);
                });
                return;
            }
            if (httpError.kind == QuoteHttpException.Kind.DEFINITIVE) {
                pendingQuoteSubmission = null;
                setQuoteSubmitting(false);
                showIntentError(message.isEmpty()
                        ? "Quote reject hua. Details check karke dobara submit karein." : message);
                headerStatus.setText("Quote rejected");
                return;
            }
        }
        pendingQuoteSubmission = uncertainSubmission;
        setQuoteSubmitting(false);
        if (uncertainSubmission == null) {
            showIntentError(message.isEmpty()
                    ? "Latest quote load nahi hua. Dobara submit karein." : message);
        } else {
            showIntentError((message.isEmpty() ? "Save confirmation nahi mili." : message)
                    + " Retry Save same secure event ko dobara verify karega; Arihant nahi khulega.");
        }
        headerStatus.setText("Quote not confirmed");
    }

    private void setQuoteSubmitting(boolean busy) {
        quoteSubmitting = busy;
        boolean pendingLocked = pendingQuoteSubmission != null;
        productInput.setEnabled(!busy && !quoteAcked && !pendingLocked);
        quantityInput.setEnabled(!busy && !quoteAcked && !pendingLocked);
        retryProductsButton.setEnabled(!busy && !pendingLocked);
        intentProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        intentSubmitButton.setText(pendingQuoteSubmission == null
                ? R.string.submit_quote : R.string.retry_quote_save);
        updateQuoteSubmitEnabled();
        headerStatus.setText(busy ? "Saving quote" : headerStatus.getText());
    }

    private void updateQuoteSubmitEnabled() {
        boolean ready = secureStorageHealthy
                && intentPanel.getVisibility() == View.VISIBLE
                && !productListLoading
                && !quoteSubmitting
                && !quoteAcked
                && selectedProduct != null
                && (pendingQuoteSubmission != null
                || !normalizedQuoteQuantity().isEmpty());
        intentSubmitButton.setEnabled(ready);
        intentSubmitButton.setText(pendingQuoteSubmission == null
                ? R.string.submit_quote : R.string.retry_quote_save);
    }

    private String normalizedQuoteQuantity() {
        return GramQuantity.normalizeWhole(String.valueOf(quantityInput.getText()));
    }

    private void invalidatePendingQuote() {
        pendingQuoteSubmission = null;
        quoteAcked = false;
        if (quotePanel != null) quotePanel.setVisibility(View.GONE);
        if (intentOpenArihantButton != null) intentOpenArihantButton.setEnabled(false);
        if (intentSubmitButton != null) intentSubmitButton.setText(R.string.submit_quote);
    }

    private void openArihantAfterQuote() {
        if (!quoteAcked || quoteSubmitting || !secureStorageHealthy) return;
        try {
            VendorSession current = sessionStore.get();
            if (!sameSession(activeIntentSession, current)) {
                showLogin();
                loginError.setText("Session expired. Vendor dobara select karein.");
                loginError.setVisibility(View.VISIBLE);
                return;
            }
            showBrowser(current);
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            showStorageAttention();
        }
    }

    private void showIntentError(String message) {
        intentError.setText(message);
        intentError.setVisibility(View.VISIBLE);
    }

    private boolean intentSessionStillVisible(VendorSession expected) {
        return intentPanel.getVisibility() == View.VISIBLE
                && sameSession(expected, activeIntentSession);
    }

    private static boolean sameSession(VendorSession first, VendorSession second) {
        return first != null
                && second != null
                && second.isUsable()
                && first.vendorId.equals(second.vendorId)
                && first.token.equals(second.token);
    }

    private void showBrowser(VendorSession session) {
        loginPanel.setVisibility(View.GONE);
        intentPanel.setVisibility(View.GONE);
        browserPanel.setVisibility(View.VISIBLE);
        vendorName.setText(session.vendorName.isEmpty() ? "Selected vendor" : session.vendorName);
        headerStatus.setText("Protected");
        if (!secureCaptureReady) configureSecureWebView();
        else openInitialArihantPage();
    }

    @SuppressLint({"SetJavaScriptEnabled", "RequiresFeature"})
    private void configureSecureWebView() {
        if (!secureStorageHealthy) {
            showStorageAttention();
            return;
        }
        try {
            outboxStore.count();
            new RejectedEventStore(this).count();
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            showStorageAttention();
            return;
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.JS_INJECTION_IN_FRAME_AND_WORLD)) {
            trackingStatus.setText("Android System WebView update required");
            headerStatus.setText("Attention");
            new AlertDialog.Builder(this)
                    .setTitle("Secure browser update required")
                    .setMessage("Automatic BUY tracking ke liye Android System WebView ko Play Store se update karein.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setGeolocationEnabled(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSaveFormData(false);
        settings.setSupportMultipleWindows(false);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(settings, true);
        }
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false);
        WebView.setWebContentsDebuggingEnabled(false);

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                Toast.makeText(this, "Downloads are blocked in secure mode", Toast.LENGTH_SHORT).show());
        webView.setWebViewClient(new SecureWebViewClient());
        webView.setWebChromeClient(new SecureChromeClient());

        JavaScriptExecutionWorld isolatedWorld = WebViewCompat.getExecutionWorld(
                webView, "sunaar_capture_isolated_v1");
        WebViewCompat.addWebMessageListener(
                webView,
                "SunaarNative",
                ArihantUrls.ALLOWED_ORIGINS,
                isolatedWorld,
                new CaptureBridge(verificationPolicy, this));
        WebViewCompat.addJavaScriptOnEvent(
                webView,
                readCaptureScript(),
                WebViewCompat.INJECTION_EVENT_DOCUMENT_END,
                ArihantUrls.ALLOWED_ORIGINS,
                isolatedWorld);
        secureCaptureReady = true;
        trackingStatus.setText(R.string.tracking_active);
        openInitialArihantPage();
    }

    private void openInitialArihantPage() {
        webView.setVisibility(View.VISIBLE);
        String recoveryLedger = verificationPolicy.restoredLedgerUrl(System.currentTimeMillis());
        webView.loadUrl(recoveryLedger.isEmpty() ? AppConstants.ARIHANT_HOME : recoveryLedger);
    }

    private String readCaptureScript() {
        try (InputStream input = getResources().openRawResource(R.raw.arihant_capture);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toString(StandardCharsets.UTF_8.name());
        } catch (Exception error) {
            throw new IllegalStateException("Secure capture script is unavailable", error);
        }
    }

    @Override
    public String previousMainFramePath() {
        return previousVerificationPath;
    }

    @Override
    public void onIntentCaptured(PurchaseIntent intent) {
        trackingStatus.setText("BUY detected - waiting for Arihant confirmation");
        boolean enqueued = enqueueAttemptReport(
                intent,
                AppConstants.ATTEMPT_STATUS_ATTEMPTED,
                "",
                intent.attemptedAtMs);
        if (enqueued) {
            try {
                verificationPolicy.acknowledgeAttemptReported(intent.id);
            } catch (IllegalStateException storageError) {
                secureStorageHealthy = false;
                verificationPolicy.blockAfterAttemptEnqueueFailure(intent.id);
                showStorageAttention();
            }
        } else {
            verificationPolicy.blockAfterAttemptEnqueueFailure(intent.id);
        }
    }

    private boolean enqueueAttemptReport(
            PurchaseIntent intent,
            String status,
            String errorMessage,
            long capturedAtMs
    ) {
        try {
            SignedEvent event = new EventFactory(this)
                    .createAttempt(intent, status, errorMessage, capturedAtMs);
            outboxStore.enqueue(event);
            DeliveryScheduler.enqueue(this);
            refreshSyncStatus();
            if (AppConstants.ATTEMPT_STATUS_ERROR.equals(status)) {
                Toast.makeText(this, "Arihant error captured securely", Toast.LENGTH_LONG).show();
            }
            return true;
        } catch (Exception error) {
            if (error instanceof IllegalStateException) {
                secureStorageHealthy = false;
                showStorageAttention();
                return false;
            }
            trackingStatus.setText("Attempt report needs attention - contact admin");
            Toast.makeText(this, "BUY attempt report queue nahi hua", Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void recoverPendingErrorOutcome() {
        if (!secureStorageHealthy) return;
        PurchaseIntent pendingError = verificationPolicy.pendingErrorOutcome();
        if (pendingError == null) return;
        boolean enqueued = enqueueAttemptReport(
                pendingError,
                AppConstants.ATTEMPT_STATUS_ERROR,
                pendingError.errorMessage,
                pendingError.errorCapturedAtMs);
        if (enqueued) verificationPolicy.acknowledgeEnqueued(pendingError.id);
        else verificationPolicy.releaseForRetry(pendingError.id);
    }

    private void recoverPendingAttemptReport() {
        if (!secureStorageHealthy) return;
        PurchaseIntent pendingAttempt = verificationPolicy.pendingAttemptReport();
        if (pendingAttempt == null) return;
        boolean enqueued = enqueueAttemptReport(
                pendingAttempt,
                AppConstants.ATTEMPT_STATUS_ATTEMPTED,
                "",
                pendingAttempt.attemptedAtMs);
        if (!enqueued) {
            verificationPolicy.blockAfterAttemptEnqueueFailure(pendingAttempt.id);
            return;
        }
        try {
            verificationPolicy.acknowledgeAttemptReported(pendingAttempt.id);
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            verificationPolicy.blockAfterAttemptEnqueueFailure(pendingAttempt.id);
            showStorageAttention();
        }
    }

    @Override
    public void onVerifiedOrder(PurchaseIntent intent, OrderCandidate candidate) {
        previousVerificationPath = "";
        trackingStatus.setText("Confirmed BUY - securing report");
        executor.execute(() -> {
            try {
                SignedEvent event = new EventFactory(this).create(intent, candidate);
                outboxStore.enqueue(event);
                verificationPolicy.acknowledgeEnqueued(intent.id);
                DeliveryScheduler.enqueue(this);
                runOnUiThread(() -> {
                    refreshSyncStatus();
                    Toast.makeText(this, "Confirmed BUY captured securely", Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                verificationPolicy.releaseForRetry(intent.id);
                runOnUiThread(() -> {
                    if (error instanceof IllegalStateException) {
                        secureStorageHealthy = false;
                        showStorageAttention();
                        return;
                    }
                    trackingStatus.setText("Capture needs attention - contact admin");
                    Toast.makeText(this, "Secure report queue nahi hua", Toast.LENGTH_LONG).show();
                    if (ArihantUrls.isLedgerPage(webView.getUrl())) {
                        webView.postDelayed(webView::reload, 1_000);
                    }
                });
            }
        });
    }

    private void refreshSyncStatus() {
        VendorSession session;
        try {
            session = sessionStore.get();
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            showStorageAttention();
            return;
        }
        boolean securePanelVisible = browserPanel.getVisibility() == View.VISIBLE
                || intentPanel.getVisibility() == View.VISIBLE;
        if (securePanelVisible && (session == null || !session.isUsable()
                || (activeIntentSession != null && !sameSession(activeIntentSession, session)))) {
            purgeBrowserData(() -> {
                showLogin();
                loginError.setText("Session expired. Vendor dobara select karein.");
                loginError.setVisibility(View.VISIBLE);
            });
            return;
        }
        if (intentPanel.getVisibility() == View.VISIBLE) return;
        if (browserPanel.getVisibility() != View.VISIBLE) return;
        if (!secureStorageHealthy || !secureCaptureReady) {
            headerStatus.setText("Attention");
            return;
        }
        int pending;
        int rejected;
        try {
            pending = outboxStore.count();
            rejected = new RejectedEventStore(this).count();
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            showStorageAttention();
            return;
        }
        if (rejected > 0) {
            trackingStatus.setText(rejected + " report rejected - contact admin");
            headerStatus.setText("Attention");
            return;
        }
        if (pending > 0) {
            trackingStatus.setText("Automatic tracking active - " + pending + " secure sync pending");
            headerStatus.setText(pending + " pending");
        } else if (!verificationPolicy.hasConfirmedIntent(System.currentTimeMillis())) {
            trackingStatus.setText(R.string.tracking_active);
            headerStatus.setText("Protected");
        }
    }

    private void confirmSignOut() {
        int pending;
        try {
            pending = outboxStore.count();
        } catch (IllegalStateException storageError) {
            Toast.makeText(this, "Secure storage needs admin attention", Toast.LENGTH_LONG).show();
            return;
        }
        if (pending > 0) {
            Toast.makeText(this, "Pending order sync hone ke baad sign out karein", Toast.LENGTH_LONG).show();
            DeliveryScheduler.enqueue(this);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Sign out?")
                .setMessage("Sunaar aur is app ki Arihant browser session dono clear ho jayengi.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign out", (dialog, which) -> signOut())
                .show();
    }

    private void signOut() {
        try {
            sessionStore.clear();
            verificationPolicy.clear();
        } catch (IllegalStateException storageError) {
            secureStorageHealthy = false;
            showStorageAttention();
            return;
        }
        previousVerificationPath = "";
        headerStatus.setText("Signing out");
        purgeBrowserData(this::showLogin);
    }

    private void showStorageAttention() {
        secureCaptureReady = false;
        headerStatus.setText("Attention");
        loginButton.setEnabled(false);
        if (productInput != null) productInput.setEnabled(false);
        if (quantityInput != null) quantityInput.setEnabled(false);
        if (retryProductsButton != null) retryProductsButton.setEnabled(false);
        if (intentSubmitButton != null) intentSubmitButton.setEnabled(false);
        if (intentOpenArihantButton != null) intentOpenArihantButton.setEnabled(false);
        if (trackingStatus != null) trackingStatus.setText("Secure storage needs attention - contact admin");
        if (webView != null) {
            webView.stopLoading();
            webView.setVisibility(View.GONE);
        }
        if (!attentionDialogShown) {
            attentionDialogShown = true;
            new AlertDialog.Builder(this)
                    .setTitle("Secure storage needs attention")
                    .setMessage("Automatic BUY tracking blocked hai. Naya BUY na karein; company admin se contact karein.")
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private void purgeBrowserData(Runnable afterPurge) {
        if (browserPurgeInProgress) return;
        browserPurgeInProgress = true;
        webView.stopLoading();
        webView.loadUrl("about:blank");
        CookieManager.getInstance().removeAllCookies(removed -> runOnUiThread(() -> {
            CookieManager.getInstance().flush();
            WebStorage.getInstance().deleteAllData();
            webView.clearCache(true);
            webView.clearHistory();
            webView.clearFormData();
            webView.clearSslPreferences();
            browserPurgeInProgress = false;
            afterPurge.run();
        }));
    }

    @Override
    protected void onDestroy() {
        statusHandler.removeCallbacks(statusPoll);
        executor.shutdownNow();
        webView.stopLoading();
        webView.setWebChromeClient(null);
        webView.setWebViewClient(null);
        webView.destroy();
        super.onDestroy();
    }

    private final class SecureWebViewClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (!request.isForMainFrame()) return false;
            String url = request.getUrl().toString();
            if (ArihantUrls.isTrustedUrl(url)) return false;
            Toast.makeText(MainActivity.this, "Only secure Arihant pages are allowed", Toast.LENGTH_SHORT).show();
            return true;
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            if (ArihantUrls.isTrustedUrl(url)) {
                String newPath = ArihantUrls.pathOf(url);
                if (ArihantUrls.pathEquals(currentMainFramePath, ArihantUrls.BUY_PATH)) {
                    previousVerificationPath = ArihantUrls.BUY_PATH;
                } else if (!verificationPolicy.hasConfirmedIntent(System.currentTimeMillis())) {
                    previousVerificationPath = currentMainFramePath;
                }
                currentMainFramePath = newPath;
            }
            pageProgress.setVisibility(View.VISIBLE);
            super.onPageStarted(view, url, favicon);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            pageProgress.setVisibility(View.GONE);
            super.onPageFinished(view, url);
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel();
            trackingStatus.setText("Secure connection blocked");
            Toast.makeText(MainActivity.this, "Arihant certificate verify nahi hua", Toast.LENGTH_LONG).show();
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame()) {
                pageProgress.setVisibility(View.GONE);
                trackingStatus.setText("Page load failed - Reload karein");
            }
            super.onReceivedError(view, request, error);
        }
    }

    private final class SecureChromeClient extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            pageProgress.setProgress(newProgress);
            pageProgress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            super.onProgressChanged(view, newProgress);
        }

        @Override
        public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
            if (ArihantUrls.isBuyPage(url)
                    && ArihantUrls.pathEquals(ArihantUrls.pathOf(view.getUrl()), ArihantUrls.BUY_PATH)) {
                long capturedAtMs = System.currentTimeMillis();
                try {
                    if (verificationPolicy.recordSuccessAlert(url, message, capturedAtMs)) {
                        previousVerificationPath = ArihantUrls.BUY_PATH;
                        trackingStatus.setText("Arihant confirmed - verifying newest BUY row");
                    } else {
                        String sanitizedError = ArihantAlertSanitizer.sanitize(message);
                        PurchaseIntent failedIntent = verificationPolicy.recordErrorAlert(
                                url, sanitizedError, capturedAtMs);
                        if (failedIntent != null) {
                            previousVerificationPath = "";
                            trackingStatus.setText("Arihant error captured - Reload to try again");
                            boolean enqueued = enqueueAttemptReport(
                                    failedIntent,
                                    AppConstants.ATTEMPT_STATUS_ERROR,
                                    failedIntent.errorMessage,
                                    failedIntent.errorCapturedAtMs);
                            if (enqueued) verificationPolicy.acknowledgeEnqueued(failedIntent.id);
                            else verificationPolicy.releaseForRetry(failedIntent.id);
                        }
                    }
                } catch (IllegalStateException storageError) {
                    secureStorageHealthy = false;
                    showStorageAttention();
                }
            }
            return super.onJsAlert(view, url, message, result);
        }
    }
}
