package com.extenza.browser;

import com.extenza.browser.plugins.PluginManagerActivity;
import com.extenza.browser.plugins.PluginNavigationState;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.app.DownloadManager;
import android.net.Uri;
import android.os.Environment;
import android.webkit.URLUtil;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(16, 18, 27);
    private static final int SURFACE = Color.rgb(29, 33, 47);
    private static final int ACCENT = Color.rgb(40, 200, 232);
    private static final int WARNING = Color.rgb(235, 174, 73);
    private static final int ERROR = Color.rgb(255, 112, 112);

    private EditText addressInput;
    private TextView statusText;
    private FrameLayout webContainer;
    private BrowserEngine browserEngine;
    private final AddressInputResolver addressResolver = new AddressInputResolver();
    private String lastUrl = "";
    private OnBackInvokedCallback backInvokedCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        buildInterface();
        browserEngine = createBrowserEngine();
        attachBrowserView();
        registerBackHandling();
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

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setPadding(dp(2), 0, 0, dp(4));
        ImageView brandMark = new ImageView(this);
        brandMark.setImageResource(R.drawable.extenza_mark);
        brandMark.setContentDescription("EXTENZA DNA mark");
        brandRow.addView(brandMark, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView brandName = new TextView(this);
        brandName.setText("EXTENZA");
        brandName.setTextColor(Color.WHITE);
        brandName.setTextSize(17);
        brandName.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        brandName.setLetterSpacing(0.14f);
        LinearLayout.LayoutParams brandNameParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
        brandNameParams.leftMargin = dp(9);
        brandRow.addView(brandName, brandNameParams);
        root.addView(brandRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38)));

        LinearLayout addressRow = new LinearLayout(this);
        addressRow.setGravity(Gravity.CENTER_VERTICAL);
        addressRow.setOrientation(LinearLayout.HORIZONTAL);
        addressInput = new EditText(this);
        addressInput.setSingleLine(true);
        addressInput.setTextColor(Color.WHITE);
        addressInput.setHintTextColor(Color.LTGRAY);
        addressInput.setHint("Search or enter address");
        addressInput.setContentDescription("Search or enter a website address");
        addressInput.setMinHeight(dp(48));
        addressInput.setTextSize(15);
        addressInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addressInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        addressInput.setPadding(dp(12), 0, dp(8), 0);
        addressInput.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(ACCENT));
        addressRow.addView(addressInput, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button goButton = makeButton("Go");
        goButton.setContentDescription("Go to the entered address or search");
        addressRow.addView(goButton, new LinearLayout.LayoutParams(dp(54), dp(48)));
        Button pluginsButton = makeButton("Plugins");
        pluginsButton.setContentDescription("Open plugin manager");
        pluginsButton.setTextSize(11);
        addressRow.addView(pluginsButton, new LinearLayout.LayoutParams(dp(76), dp(48)));
        root.addView(addressRow);
        pluginsButton.setOnClickListener(view -> {
            Intent managerIntent = new Intent(MainActivity.this, PluginManagerActivity.class);
            managerIntent.putExtra(PluginManagerActivity.EXTRA_CURRENT_URL, lastUrl);
            startActivity(managerIntent);
        });

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        Button backButton = makeButton("Back");
        backButton.setContentDescription("Go back");
        Button forwardButton = makeButton("Forward");
        forwardButton.setContentDescription("Go forward");
        Button reloadButton = makeButton("Reload");
        reloadButton.setContentDescription("Reload page");
        Button stopButton = makeButton("Stop");
        stopButton.setContentDescription("Stop loading page");
        controls.addView(backButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(forwardButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(reloadButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(stopButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        root.addView(controls);

        statusText = new TextView(this);
        statusText.setTextColor(ACCENT);
        statusText.setTextSize(12);
        statusText.setPadding(dp(4), dp(5), dp(4), dp(5));
        statusText.setText("Ready · EXTENZA");
        statusText.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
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
        backButton.setOnClickListener(view -> navigateBack());
        forwardButton.setOnClickListener(view -> {
            if (browserEngine != null) browserEngine.goForward();
        });
        reloadButton.setOnClickListener(view -> {
            if (browserEngine != null) browserEngine.reload();
        });
        stopButton.setOnClickListener(view -> {
            if (browserEngine != null) {
                browserEngine.stopLoading();
                showTransportStatus(lastUrl, "Stopped");
            }
        });
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12);
        button.setMinHeight(dp(48));
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(SURFACE));
        return button;
    }

    private BrowserEngine createBrowserEngine() {
        return new WebViewBrowserEngine(this, new BrowserEngine.Listener() {
            @Override
            public boolean shouldAllowNavigation(String url) {
                return handleNavigationRequest(url);
            }

            @Override
            public void onPageStarted(String url) {
                lastUrl = url;
                addressInput.setText(url);
                showTransportStatus(url, "Loading");
            }

            @Override
            public void onPageFinished(String url) {
                lastUrl = url;
                PluginNavigationState.update(url);
                addressInput.setText(url);
                showTransportStatus(url, "Ready");
            }

            @Override
            public void onMainFrameError() {
                showTransportFailure(lastUrl);
            }

            @Override
            public void onTlsError() {
                statusText.setText("Connection blocked · Certificate error");
                statusText.setTextColor(ERROR);
            }

            @Override
            public void onRendererGone() {
                recoverFromRendererExit();
            }

            @Override
            public void onDownloadRequested(String url, String userAgent,
                    String contentDisposition, String mimeType, long contentLength) {
                enqueueDownload(url, userAgent, contentDisposition, mimeType);
            }

            @Override
            public void onPopupBlocked(boolean userInitiated) {
                if (userInitiated) {
                    Toast.makeText(MainActivity.this,
                            "Pop-up windows are blocked in this version",
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFileChooserRequested() {
                Toast.makeText(MainActivity.this,
                        "File uploads are not available in this version",
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void attachBrowserView() {
        if (browserEngine == null) return;
        webContainer.addView(browserEngine.getView(), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private boolean handleNavigationRequest(String rawUrl) {
        if (isAllowedHttpUrl(rawUrl)) return true;
        statusText.setText("Blocked · Only HTTP and HTTPS pages are supported");
        statusText.setTextColor(ERROR);
        Toast.makeText(this, "This address type is not supported", Toast.LENGTH_SHORT).show();
        return false;
    }

    private void submitAddress() {
        String input = addressInput.getText().toString().trim();
        if (input.isEmpty()) return;
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(addressInput.getWindowToken(), 0);
        AddressInputResolver.Result resolution = addressResolver.resolve(input);
        if (resolution.getKind() == AddressInputResolver.Kind.INVALID) {
            statusText.setText("Blocked · Use a valid HTTP or HTTPS address");
            statusText.setTextColor(ERROR);
            Toast.makeText(this, "Only HTTP and HTTPS addresses are allowed",
                    Toast.LENGTH_LONG).show();
            return;
        }
        loadAddress(resolution.getDestination());
    }

    private boolean isAllowedHttpUrl(String raw) {
        return addressResolver.isAllowedHttpUrl(raw);
    }

    private boolean isHttpsUrl(String raw) {
        return addressResolver.isHttpsUrl(raw);
    }

    private void showTransportStatus(String url, String state) {
        if (!isAllowedHttpUrl(url)) {
            statusText.setText(state);
            statusText.setTextColor(ACCENT);
        } else if (isHttpsUrl(url)) {
            statusText.setText(state + " · Secure HTTPS");
            statusText.setTextColor(ACCENT);
        } else {
            statusText.setText(state + " · Not secure · HTTP");
            statusText.setTextColor(WARNING);
        }
    }

    private void showTransportFailure(String url) {
        if (!isAllowedHttpUrl(url)) {
            statusText.setText("Page failed to load · Check connection or address");
        } else if (isHttpsUrl(url)) {
            statusText.setText("Page failed to load · HTTPS");
        } else {
            statusText.setText("Page failed to load · Not secure · HTTP");
        }
        statusText.setTextColor(ERROR);
    }

    private void loadAddress(String url) {
        if (browserEngine == null || !isAllowedHttpUrl(url)) return;
        lastUrl = url;
        addressInput.setText(url);
        showTransportStatus(url, "Loading");
        browserEngine.loadUrl(url);
    }

    private void enqueueDownload(String rawUrl, String userAgent,
                                  String contentDisposition, String mimeType) {
        final Uri uri;
        try {
            uri = Uri.parse(rawUrl);
        } catch (RuntimeException exception) {
            Toast.makeText(this, "Download address is invalid", Toast.LENGTH_SHORT).show();
            return;
        }
        String scheme = uri.getScheme();
        if (uri.getHost() == null || scheme == null
                || (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme))) {
            Toast.makeText(this, "Only HTTP and HTTPS downloads are supported",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            String filename = URLUtil.guessFileName(rawUrl, contentDisposition, mimeType);
            if (filename == null || filename.trim().isEmpty()) filename = "download";
            filename = filename.replace('/', '_').replace('\\', '_').replaceAll("\\p{Cntrl}", "_").replace("..", "_");
            if (filename.length() > 120) filename = filename.substring(0, 120);
            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle(filename);
            request.setDescription("Downloading with EXTENZA");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(false);
            if (mimeType != null && !mimeType.trim().isEmpty()) request.setMimeType(mimeType);
            if (userAgent != null && !userAgent.trim().isEmpty()) {
                request.addRequestHeader("User-Agent", userAgent);
            }
            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) throw new IllegalStateException("Download service unavailable");
            manager.enqueue(request);
            Toast.makeText(this, "Download started · " + filename, Toast.LENGTH_SHORT).show();
        } catch (RuntimeException exception) {
            Toast.makeText(this, "Could not start download", Toast.LENGTH_LONG).show();
        }
    }

    private void recoverFromRendererExit() {
        String restoreUrl = lastUrl;
        if (browserEngine != null) {
            webContainer.removeView(browserEngine.getView());
            browserEngine.destroy();
        }
        browserEngine = createBrowserEngine();
        attachBrowserView();
        statusText.setText("Browser renderer restarted");
        statusText.setTextColor(ACCENT);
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
            backInvokedCallback = this::navigateBackOrFinish;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backInvokedCallback);
        }
    }

    private void navigateBack() {
        if (browserEngine != null && browserEngine.canGoBack()) browserEngine.goBack();
    }

    private void navigateBackOrFinish() {
        if (browserEngine != null && browserEngine.canGoBack()) browserEngine.goBack();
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
        if (browserEngine != null) {
            webContainer.removeView(browserEngine.getView());
            browserEngine.destroy();
            browserEngine = null;
        }
        super.onDestroy();
    }
}
