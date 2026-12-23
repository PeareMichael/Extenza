package com.extenza.browser;

import android.view.View;

/**
 * Engine-neutral contract used by the browser shell.
 *
 * Implementations own all engine-specific objects and must not expose them
 * through this interface or to website content.
 */
public interface BrowserEngine {
    interface Listener {
        boolean shouldAllowNavigation(String url);
        void onPageStarted(String url);
        void onPageFinished(String url);
        void onMainFrameError();
        void onTlsError();
        void onRendererGone();
        void onDownloadRequested(String url, String userAgent, String contentDisposition,
                                String mimeType, long contentLength);
        void onPopupBlocked(boolean userInitiated);
        void onFileChooserRequested();
    }

    View getView();
    void loadUrl(String url);
    void stopLoading();
    void reload();
    boolean canGoBack();
    void goBack();
    boolean canGoForward();
    void goForward();
    void destroy();
}
