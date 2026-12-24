package com.extenza.browser.plugins;

/**
 * Process-local, host-owned snapshot of the latest bounded plugin information panel.
 * It contains only content already approved by PluginUiPanelContract and is rendered
 * as native Android text by the browser; plugin markup and script are never loaded.
 */
public final class PluginUiPanelState {
    private static volatile Panel latest;

    private PluginUiPanelState() { }

    public static void publish(String pluginId, String title, String message) {
        if (pluginId == null || title == null || message == null) {
            throw new IllegalArgumentException("Plugin panel fields are required");
        }
        latest = new Panel(pluginId, title, message);
    }

    public static Panel get() { return latest; }

    public static void clear(String pluginId) {
        Panel current = latest;
        if (current != null && current.pluginId.equals(pluginId)) latest = null;
    }

    public static final class Panel {
        private final String pluginId;
        private final String title;
        private final String message;

        private Panel(String pluginId, String title, String message) {
            this.pluginId = pluginId;
            this.title = title;
            this.message = message;
        }

        public String getPluginId() { return pluginId; }
        public String getTitle() { return title; }
        public String getMessage() { return message; }
    }
}
