package com.extenza.browser;

import com.extenza.browser.plugins.PluginManagerActivity;
import com.extenza.browser.plugins.PluginNavigationState;
import com.extenza.browser.plugins.PluginUiPanelState;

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
    private static final int BACKGROUND = Color.rgb(10, 13, 22);
    private static final int SURFACE = Color.rgb(20, 26, 40);
    private static final int SURFACE_RAISED = Color.rgb(27, 35, 53);
    private static final int OUTLINE = Color.rgb(49, 65, 91);
    private static final int ACCENT = Color.rgb(65, 205, 245);
    private static final int WARNING = Color.rgb(235, 174, 73);
    private static final int ERROR = Color.rgb(255, 112, 112);
    private static final int REQUEST_PLUGIN_MANAGER = 7201;
    private static final String EXTRA_PANEL_PLUGIN_ID = "com.extenza.browser.plugins.PANEL_PLUGIN_ID";
    private static final String EXTRA_PANEL_TITLE = "com.extenza.browser.plugins.PANEL_TITLE";
    private static final String EXTRA_PANEL_MESSAGE = "com.extenza.browser.plugins.PANEL_MESSAGE";

    private EditText addressInput;
    private TextView statusText;
    private FrameLayout webContainer;
    private LinearLayout pluginPanelContainer;
    private BrowserEngine browserEngine;
    private final AddressInputResolver addressResolver = new AddressInputResolver();
    private String lastUrl = "";
    private OnBackInvokedCallback backInvokedCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        hideSystemNavigationBar();
        buildInterface();
        browserEngine = createBrowserEngine();
        attachBrowserView();
        registerBackHandling();
        if (savedInstanceState != null) {
            String restored = savedInstanceState.getString("lastUrl", "");
            if (isAllowedHttpUrl(restored)) loadAddress(restored);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        hideSystemNavigationBar();
        renderPluginPanel();
    }


    /** Hide the Android navigation bar while EXTENZA is foregrounded. */
    private void hideSystemNavigationBar() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(android.view.WindowInsets.Type.navigationBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemNavigationBar();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PLUGIN_MANAGER || resultCode != RESULT_OK || data == null) return;
        String pluginId = data.getStringExtra(EXTRA_PANEL_PLUGIN_ID);
        String title = data.getStringExtra(EXTRA_PANEL_TITLE);
        String message = data.getStringExtra(EXTRA_PANEL_MESSAGE);
        if (pluginId == null || pluginId.trim().isEmpty() || pluginId.length() > 128
                || title == null || title.trim().isEmpty()
                || title.length() > com.extenza.browser.plugins.PluginUiPanelContract.MAX_TITLE_LENGTH
                || message == null || message.trim().isEmpty()
                || message.length() > com.extenza.browser.plugins.PluginUiPanelContract.MAX_MESSAGE_LENGTH) {
            statusText.setText("Diagnostics report could not be restored from Plugin Manager");
            statusText.setTextColor(ERROR);
            return;
        }
        PluginUiPanelState.publish(pluginId, title, message);
        renderPluginPanel();
    }

    private void renderPluginPanel() {
        if (pluginPanelContainer == null) return;
        PluginUiPanelState.Panel report = PluginUiPanelState.get();
        pluginPanelContainer.removeAllViews();
        if (report == null) {
            pluginPanelContainer.setVisibility(android.view.View.GONE);
            return;
        }
        pluginPanelContainer.setVisibility(android.view.View.VISIBLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackground(roundedBackground(SURFACE, OUTLINE, 14));
        TextView heading = new TextView(this);
        heading.setText(report.getTitle() + "  ·  " + report.getPluginId());
        heading.setTextColor(ACCENT);
        heading.setTextSize(13);
        heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        card.addView(heading);
        TextView body = new TextView(this);
        body.setText(report.getMessage());
        body.setTextColor(Color.rgb(225, 233, 246));
        body.setTextSize(12);
        body.setPadding(0, dp(6), 0, dp(4));
        card.addView(body);
        Button dismiss = makeButton("Dismiss diagnostics report");
        dismiss.setOnClickListener(view -> {
            PluginUiPanelState.clear(report.getPluginId());
            renderPluginPanel();
        });
        card.addView(dismiss, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38)));
        pluginPanelContainer.addView(card);
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);
        root.setPadding(dp(16), dp(12), dp(16), dp(10));
        // Android 15+ enforces edge-to-edge for newer target SDKs. Apply the
        // system-bar insets so the browser controls remain clear of status/nav bars.
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(16) + insets.getSystemWindowInsetLeft(),
                    dp(12) + insets.getSystemWindowInsetTop(),
                    dp(16) + insets.getSystemWindowInsetRight(),
                    dp(10) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setPadding(dp(2), 0, 0, dp(8));
        ImageView brandMark = new ImageView(this);
        brandMark.setImageResource(R.drawable.extenza_mark);
        brandMark.setContentDescription("EXTENZA DNA mark");
        brandRow.addView(brandMark, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView brandName = new TextView(this);
        brandName.setText("EXTENZA");
        brandName.setTextColor(Color.WHITE);
        brandName.setTextSize(18);
        brandName.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        brandName.setLetterSpacing(0.14f);
        LinearLayout.LayoutParams brandNameParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
        brandNameParams.leftMargin = dp(9);
        brandRow.addView(brandName, brandNameParams);
        TextView brandTagline = new TextView(this);
        brandTagline.setText("EXPLORE WITHOUT LIMITS");
        brandTagline.setTextColor(Color.rgb(133, 151, 179));
        brandTagline.setTextSize(8);
        brandTagline.setLetterSpacing(0.16f);
        LinearLayout.LayoutParams taglineParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(24));
        taglineParams.leftMargin = dp(10);
        brandRow.addView(brandTagline, taglineParams);
        root.addView(brandRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44)));

        LinearLayout addressRow = new LinearLayout(this);
        addressRow.setGravity(Gravity.CENTER_VERTICAL);
        addressRow.setOrientation(LinearLayout.HORIZONTAL);
        addressRow.setPadding(dp(10), 0, dp(4), 0);
        addressRow.setBackground(roundedBackground(SURFACE_RAISED, OUTLINE, 16));
        addressInput = new EditText(this);
        addressInput.setSingleLine(true);
        addressInput.setTextColor(Color.WHITE);
        addressInput.setHintTextColor(Color.rgb(137, 151, 174));
        addressInput.setHint("Search or enter address");
        addressInput.setContentDescription("Search or enter a website address");
        addressInput.setMinHeight(dp(52));
        addressInput.setTextSize(14);
        addressInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addressInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        addressInput.setPadding(dp(4), 0, dp(8), 0);
        addressInput.setBackgroundColor(Color.TRANSPARENT);
        addressRow.addView(addressInput, new LinearLayout.LayoutParams(0, dp(52), 1));
        Button goButton = makeButton("GO");
        goButton.setContentDescription("Go to the entered address or search");
        addressRow.addView(goButton, new LinearLayout.LayoutParams(dp(54), dp(44)));
        Button pluginsButton = makeButton("Plugins");
        pluginsButton.setContentDescription("Open plugin manager");
        pluginsButton.setTextSize(10);
        addressRow.addView(pluginsButton, new LinearLayout.LayoutParams(dp(72), dp(44)));
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(60));
        addressParams.bottomMargin = dp(10);
        root.addView(addressRow, addressParams);
        pluginsButton.setOnClickListener(view -> {
            Intent managerIntent = new Intent(MainActivity.this, PluginManagerActivity.class);
            managerIntent.putExtra(PluginManagerActivity.EXTRA_CURRENT_URL, lastUrl);
            startActivityForResult(managerIntent, REQUEST_PLUGIN_MANAGER);
        });

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        Button backButton = makeButton("‹");
        backButton.setContentDescription("Go back");
        Button forwardButton = makeButton("›");
        forwardButton.setContentDescription("Go forward");
        Button reloadButton = makeButton("↻");
        reloadButton.setContentDescription("Reload page");
        Button stopButton = makeButton("×");
        stopButton.setContentDescription("Stop loading page");
        backButton.setTextSize(24);
        forwardButton.setTextSize(24);
        reloadButton.setTextSize(22);
        stopButton.setTextSize(22);
        addControl(controls, backButton);
        addControl(controls, forwardButton);
        addControl(controls, reloadButton);
        addControl(controls, stopButton);
        LinearLayout.LayoutParams controlsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        controlsParams.bottomMargin = dp(4);
        root.addView(controls, controlsParams);

        statusText = new TextView(this);
        statusText.setTextColor(ACCENT);
        statusText.setTextSize(10);
        statusText.setLetterSpacing(0.03f);
        statusText.setPadding(dp(10), dp(6), dp(10), dp(6));
        statusText.setBackground(roundedBackground(SURFACE, OUTLINE, 12));
        statusText.setText("Ready · EXTENZA");
        statusText.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(statusText);

        pluginPanelContainer = new LinearLayout(this);
        pluginPanelContainer.setOrientation(LinearLayout.VERTICAL);
        pluginPanelContainer.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams pluginPanelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pluginPanelParams.topMargin = dp(8);
        root.addView(pluginPanelContainer, pluginPanelParams);

        webContainer = new FrameLayout(this);
        webContainer.setBackgroundColor(Color.BLACK);
        webContainer.setClipToOutline(true);
        webContainer.setBackground(roundedBackground(Color.BLACK, OUTLINE, 12));
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        webParams.topMargin = dp(8);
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
        button.setTextSize(11);
        button.setMinHeight(dp(48));
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(false);
        button.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        button.setTextColor(Color.WHITE);
        button.setBackground(roundedBackground(SURFACE_RAISED, OUTLINE, 14));
        button.setStateListAnimator(null);
        return button;
    }

    private android.graphics.drawable.GradientDrawable roundedBackground(
            int fill, int stroke, int radiusDp) {
        android.graphics.drawable.GradientDrawable drawable =
                new android.graphics.drawable.GradientDrawable();
        drawable.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private void addControl(LinearLayout row, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1);
        params.leftMargin = dp(3);
        params.rightMargin = dp(3);
        row.addView(button, params);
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
        if (!addressResolver.isAllowedHttpUrl(rawUrl)) {
            Toast.makeText(this, "Only valid HTTP and HTTPS downloads are supported",
                    Toast.LENGTH_LONG).show();
            return;
        }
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
