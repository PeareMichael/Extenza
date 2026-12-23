package com.extenza.browser.plugins;

import java.io.IOException;

/** Authenticated user-controlled enablement preference for an installed plugin version. */
public interface PluginLifecycleStore {
    boolean isEnabled(String pluginId, String pluginVersion) throws IOException;
    void setEnabled(String pluginId, String pluginVersion, boolean enabled,
                    long updatedAtEpochMillis) throws IOException;
    void removeAllForPlugin(String pluginId) throws IOException;
}
