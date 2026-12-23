package com.extenza.browser.plugins;

import android.content.Context;
import java.io.File;
import java.io.IOException;

/** Creates the authenticated app-private plugin lifecycle store. */
public final class PluginLifecycleStores {
    private PluginLifecycleStores() { }

    public static PluginLifecycleStore create(Context context) throws IOException {
        if (context == null) throw new IllegalArgumentException("Context is required");
        Context app = context.getApplicationContext();
        if (app == null) throw new IOException("Application context is unavailable");
        return new FilePluginLifecycleStore(new File(app.getFilesDir(), "plugin-lifecycle"),
                new AndroidKeystorePluginLifecycleIntegrity());
    }
}
