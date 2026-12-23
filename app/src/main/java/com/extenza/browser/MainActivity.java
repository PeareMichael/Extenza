package com.extenza.browser;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.net.http.SslError;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(16, 18, 27);
    private static final int SURFACE = Color.rgb(29, 33, 47);
    private static final int ACCENT = Color.rgb(40, 200, 232);
    private static final String SEARCH_URL = "https://duckduckgo.com/?q=";

    private EditText addressInput;
    private TextView statusText;
    private FrameLayout webContainer;
    private WebView webView;
    private String lastUrl = "";
    private OnBackInvokedCallback backInvokedCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        buildInterface();
        webView = createWebView();
        registerBackHandling();
        webContainer.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        if (savedInstanceState != null) {
            String restored = savedInstanceState.getString("lastUrl", "");
            if (isAllowedHttpUrl(restored)) loadAddress(restored);
        }
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);
        root.setPadding(dp(10), dp(8), dp(10), dp(6));
        // Android 15+ enforces edge-to-edge for newer target SDKs. Apply the
        // system-bar insets so the browser controls remain clear of status/nav bars.
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(10) + insets.getSystemWindowInsetLeft(),
                    dp(8) + insets.getSystemWindowInsetTop(),
                    dp(10) + insets.getSystemWindowInsetRight(),
                    dp(6) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        LinearLayout addressRow = new LinearLayout(this);
        addressRow.setGravity(Gravity.CENTER_VERTICAL);
        addressRow.setOrientation(LinearLayout.HORIZONTAL);
        addressInput = new EditText(this);
        addressInput.setSingleLine(true);
        addressInput.setTextColor(Color.WHITE);
        addressInput.setHintTextColor(Color.LTGRAY);
        addressInput.setHint("Search or enter address");
        addressInput.setTextSize(15);
        addressInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addressInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        addressInput.setPadding(dp(12), 0, dp(8), 0);
        addressInput.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        addressRow.addView(addressInput, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button goButton = makeButton("Go");
        addressRow.addView(goButton, new LinearLayout.LayoutParams(dp(58), dp(48)));
        root.addView(addressRow);

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        Button backButton = makeButton("Back");
        Button forwardButton = makeButton("Forward");
        Button reloadButton = makeButton("Reload");
        Button stopButton = makeButton("Stop");
        controls.addView(backButton, new LinearLayout.LayoutParams(0, dp(42), 1));
        controls.addView(forwardButton, new LinearLayout.LayoutParams(0, dp(42), 1));
        controls.addView(reloadButton, new LinearLayout.LayoutParams(0, dp(42), 1));
        controls.addView(stopButton, new LinearLayout.LayoutParams(0, dp(42), 1));
        root.addView(controls);

        statusText = new TextView(this);
        statusText.setTextColor(ACCENT);
        statusText.setTextSize(12);
        statusText.setPadding(dp(4), dp(5), dp(4), dp(5));
        statusText.setText("Ready · WebView evaluation prototype");
        root.addView(statusText);

        webContainer = new FrameLayout(this);
        webContainer.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        webParams.topMargin = dp(4);
        root.addView(webContainer, webParams);
        setContentView(root);

        goButton.setOnClickListener(view -> submitAddress());
        addressInput.setOnEditorActionListener((view, actionId, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_UP;
            if (actionId == EditorInfo.IME_ACTION_GO || enter) {
                submitAddress();
                return true;
            }
            return false;
        });
        backButton.setOnClickListener(view -> {
            if (webView != null && webView.canGoBack()) webView.goBack();
        });
        forwardButton.setOnClickListener(view -> {
            if (webView != null && webView.canGoForward()) webView.goForward();
        });
        reloadButton.setOnClickListener(view -> {
            if (webView != null) webView.reload();
        });
        stopButton.setOnClickListener(view -> {
            if (webView != null) {
                webView.stopLoading();
                statusText.setText("Stopped");
            }
        });
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(SURFACE));
        return button;
    }

    private WebView createWebView() {
        WebView view = new WebView(this);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);

        // No addJavascriptInterface: open websites receive no privileged host API.
        view.setWebChromeClient(new WebChromeClient());
        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest request) {
                return !handleNavigationRequest(request.getUrl().toString());
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView web, String url) {
                return !handleNavigationRequest(url);
            }
            @Override
            public void onPageStarted(WebView web, String url, android.graphics.Bitmap favicon) {
                lastUrl = url;
                addressInput.setText(url);
                statusText.setText("Loading…");
            }
            @Override
            public void onPageFinished(WebView web, String url) {
                lastUrl = url;
                addressInput.setText(url);
                statusText.setText("Ready");
            }
            @Override
            public void onReceivedError(WebView web, WebResourceRequest request,
                                        WebResourceError error) {
                if (request.isForMainFrame()) {
                    statusText.setText("Page failed to load · Check connection or address");
                }
            }
            @Override
            public void onReceivedSslError(WebView web, SslErrorHandler handler, SslError error) {
                handler.cancel();
                statusText.setText("Connection blocked · Certificate error");
            }
            @Override
            public boolean onRenderProcessGone(WebView web,
                    android.webkit.RenderProcessGoneDetail detail) {
                recoverFromRendererExit(web);
                return true;
            }
        });
        view.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                Toast.makeText(this, "Downloads are not enabled in this prototype",
                        Toast.LENGTH_SHORT).show());
        return view;
    }

    private boolean handleNavigationRequest(String rawUrl) {
        if (isAllowedHttpUrl(rawUrl)) return true;
        statusText.setText("Blocked · Only HTTP and HTTPS pages are supported");
        Toast.makeText(this, "This address type is not supported", Toast.LENGTH_SHORT).show();
        return false;
    }

    private void submitAddress() {
        String input = addressInput.getText().toString().trim();
        if (input.isEmpty()) return;
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(addressInput.getWindowToken(), 0);
        String destination = resolveInput(input);
        if (destination == null) {
            statusText.setText("Blocked · Use a valid HTTP or HTTPS address");
            Toast.makeText(this, "Only HTTP and HTTPS addresses are allowed",
                    Toast.LENGTH_LONG).show();
            return;
        }
        loadAddress(destination);
    }

    private String resolveInput(String input) {
        Uri supplied = Uri.parse(input);
        String scheme = supplied.getScheme();
        if (scheme != null) {
            if (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) return null;
            return isAllowedHttpUrl(input) ? input : null;
        }
        boolean addressLike = !input.contains(" ")
                && (input.contains(".") || input.equalsIgnoreCase("localhost")
                || input.startsWith("["));
        if (addressLike) {
            String candidate = "https://" + input;
            return isAllowedHttpUrl(candidate) ? candidate : null;
        }
        return SEARCH_URL + Uri.encode(input);
    }

    private boolean isAllowedHttpUrl(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        Uri uri = Uri.parse(raw);
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http")
                || scheme.equalsIgnoreCase("https"))) return false;
        String host = uri.getHost();
        if (host == null || host.isEmpty()) return false;
        if (host.indexOf(' ') >= 0 || host.indexOf('\\') >= 0) return false;
        if (raw.indexOf('\n') >= 0 || raw.indexOf('\r') >= 0 || raw.indexOf('\t') >= 0) return false;
        if (uri.getUserInfo() != null) return false;
        int port = uri.getPort();
        return port == -1 || (port >= 1 && port <= 65535);
    }

    private void loadAddress(String url) {
        if (webView == null || !isAllowedHttpUrl(url)) return;
        lastUrl = url;
        addressInput.setText(url);
        statusText.setText("Loading…");
        webView.loadUrl(url);
    }

    private void recoverFromRendererExit(WebView crashedView) {
        String restoreUrl = lastUrl;
        webContainer.removeView(crashedView);
        crashedView.destroy();
        webView = createWebView();
        webContainer.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        statusText.setText("Browser renderer restarted");
        if (isAllowedHttpUrl(restoreUrl)) loadAddress(restoreUrl);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putString("lastUrl", lastUrl);
        super.onSaveInstanceState(outState);
    }

    private void registerBackHandling() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback = () -> navigateBackOrFinish();
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backInvokedCallback);
        }
    }

    private void navigateBackOrFinish() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else finish();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // Predictive back uses OnBackInvokedDispatcher on Android 13+.
        // Preserve hardware/legacy back behaviour on older Android versions.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                && event.getKeyCode() == KeyEvent.KEYCODE_BACK
                && event.getAction() == KeyEvent.ACTION_UP) {
            navigateBackOrFinish();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && backInvokedCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backInvokedCallback);
            backInvokedCallback = null;
        }
        if (webView != null) {
            webContainer.removeView(webView);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
