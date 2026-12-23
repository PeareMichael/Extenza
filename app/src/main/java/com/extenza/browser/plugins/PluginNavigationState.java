package com.extenza.browser.plugins;

import java.net.URI;

/** Process-local last successfully loaded HTTP(S) browser URL for least-privilege navigation reads. */
public final class PluginNavigationState {
    private static volatile String currentUrl = "";

    private PluginNavigationState() { }

    public static void update(String candidate) {
        if (candidate == null) {
            currentUrl = "";
            return;
        }
        try {
            URI uri = URI.create(candidate);
            String scheme = uri.getScheme();
            if (uri.getHost() == null || !("http".equalsIgnoreCase(scheme)
                    || "https".equalsIgnoreCase(scheme))) {
                currentUrl = "";
                return;
            }
            currentUrl = candidate;
        } catch (RuntimeException exception) {
            currentUrl = "";
        }
    }

    public static String currentUrl() {
        return currentUrl;
    }
}
