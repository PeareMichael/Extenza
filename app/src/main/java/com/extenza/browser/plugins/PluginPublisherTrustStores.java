package com.extenza.browser.plugins;

import android.content.Context;
import java.io.File;
import java.io.IOException;

/** Creates the app-private publisher trust store with its dedicated Keystore key. */
public final class PluginPublisherTrustStores {
    private PluginPublisherTrustStores() { }

    public static PluginPublisherTrustStore create(Context context) throws IOException {
        if (context == null) throw new IllegalArgumentException("Context is required");
        Context app = context.getApplicationContext();
        if (app == null) throw new IOException("Application context is unavailable");
        File directory = new File(app.getFilesDir(), "publisher-trust");
        return new FilePluginPublisherTrustStore(directory,
                new AndroidKeystorePluginPublisherTrustIntegrity());
    }
}
