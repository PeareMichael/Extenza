package com.extenza.browser;

import android.content.Context;
import android.os.Build;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.net.http.SslError;

/**
 * Android System WebView adapter.
 *
 * WebView is deliberately contained in this class. The browser shell and
 * browser-domain contracts depend only on BrowserEngine.
 */
public final class WebViewBrowserEngine implements BrowserEngine {
    private final Listener listener;
    private WebView webView;

    public WebViewBrowserEngine(Context context, Listener listener) {
        if (context == null) throw new IllegalArgumentException("context is required");
        if (listener == null) throw new IllegalArgumentException("listener is required");
        this.listener = listener;
        this.webView = createWebView(context);
    }

    @Override
    public android.view.View getView() {
        return webView;
    }

    @Override
    public void loadUrl(String url) {
        if (webView != null) webView.loadUrl(url);
    }

    @Override
    public void stopLoading() {
        if (webView != null) webView.stopLoading();
    }

    @Override
    public void reload() {
        if (webView != null) webView.reload();
    }

    @Override
    public boolean canGoBack() {
        return webView != null && webView.canGoBack();
    }

    @Override
    public void goBack() {
        if (canGoBack()) webView.goBack();
    }

    @Override
    public boolean canGoForward() {
        return webView != null && webView.canGoForward();
    }

    @Override
    public void goForward() {
        if (canGoForward()) webView.goForward();
    }

    @Override
    public void destroy() {
        if (webView == null) return;
        webView.stopLoading();
        webView.removeAllViews();
        webView.destroy();
        webView = null;
    }

    private WebView createWebView(Context context) {
        WebView view = new WebView(context);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false);

        // No addJavascriptInterface: websites receive no privileged host API.
        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView web, boolean isDialog,
                                          boolean isUserGesture,
                                          android.os.Message resultMsg) {
                listener.onPopupBlocked(isUserGesture);
                return false;
            }

            @Override
            public boolean onShowFileChooser(WebView web,
                    ValueCallback<android.net.Uri[]> filePathCallback,
                    FileChooserParams fileChooserParams) {
                filePathCallback.onReceiveValue(null);
                listener.onFileChooserRequested();
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.deny();
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(
                    String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }
        });
        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest request) {
                return !listener.shouldAllowNavigation(request.getUrl().toString());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView web, String url) {
                return !listener.shouldAllowNavigation(url);
            }

            @Override
            public void onPageStarted(WebView web, String url,
                                      android.graphics.Bitmap favicon) {
                listener.onPageStarted(url);
            }

            @Override
            public void onPageFinished(WebView web, String url) {
                listener.onPageFinished(url);
            }

            @Override
            public void onReceivedError(WebView web, WebResourceRequest request,
                                        WebResourceError error) {
                if (request.isForMainFrame()) listener.onMainFrameError();
            }

            @Override
            public void onReceivedSslError(WebView web, SslErrorHandler handler,
                                           SslError error) {
                handler.cancel();
                listener.onTlsError();
            }

            @Override
            public boolean onRenderProcessGone(
                    WebView web, android.webkit.RenderProcessGoneDetail detail) {
                listener.onRendererGone();
                return true;
            }
        });
        view.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) ->
                listener.onDownloadRequested(url, userAgent, contentDisposition,
                        mimeType, contentLength));
        return view;
    }
}
