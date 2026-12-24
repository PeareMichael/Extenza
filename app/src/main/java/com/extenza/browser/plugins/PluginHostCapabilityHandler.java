package com.extenza.browser.plugins;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Native handler for bounded browser-navigation and plugin-scoped storage capabilities. */
public final class PluginHostCapabilityHandler
        implements PluginJavaScriptRuntime.CapabilityHandler {
    private final PluginNamespaceStore storage;
    private final PluginCapabilityDispatcher.NavigationSnapshot navigationSnapshot;
    private final Context applicationContext;
    private final WeakReference<Activity> hostActivity;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final Map<String, Long> LAST_TOAST = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_PANEL = new java.util.concurrent.ConcurrentHashMap<>();

    public PluginHostCapabilityHandler(PluginNamespaceStore storage) {
        this(storage, () -> null, null);
    }

    public PluginHostCapabilityHandler(PluginNamespaceStore storage,
            PluginCapabilityDispatcher.NavigationSnapshot navigationSnapshot) {
        this(storage, navigationSnapshot, null);
    }

    public PluginHostCapabilityHandler(PluginNamespaceStore storage,
            PluginCapabilityDispatcher.NavigationSnapshot navigationSnapshot, Context context) {
        if (storage == null || navigationSnapshot == null) {
            throw new IllegalArgumentException("Plugin storage and navigation snapshot are required");
        }
        this.storage = storage;
        this.navigationSnapshot = navigationSnapshot;
        this.applicationContext = context == null ? null : context.getApplicationContext();
        this.hostActivity = new WeakReference<>(context instanceof Activity ? (Activity) context : null);
    }

    @Override
    public void handle(PluginSession session, String capabilityId,
                       Map<String, Object> payload,
                       PluginJavaScriptRuntime.CapabilityResultCallback callback) {
        if (session == null || !session.isActive() || !session.isPackageAcceptedForPersonalUse()
                || callback == null) {
            if (callback != null) callback.onError("inactive-or-untrusted-session");
            return;
        }
        try {
            if ("browser.navigation.read".equals(capabilityId)) {
                requireKeys(payload);
                callback.onResult(navigationResult(navigationSnapshot.currentUrl()));
                return;
            }
            if ("ui.panel.show".equals(capabilityId)) {
                PluginUiPanelContract.PanelContent panel =
                        PluginUiPanelContract.validate(payload);
                showPanel(session, panel.getTitle(), panel.getMessage(), callback);
                return;
            }
            if ("ui.toast.show".equals(capabilityId)) {
                requireKeys(payload, "message");
                showToast(session, requireToastMessage(payload.get("message")), callback);
                return;
            }
            if ("storage.plugin.read".equals(capabilityId)) {
                requireKeys(payload, "key");
                String key = requireString(payload.get("key"));
                Map<String, Object> result = new LinkedHashMap<>();
                synchronized (session) {
                    if (!session.isActive()) {
                        callback.onError("inactive-or-untrusted-session");
                        return;
                    }
                    String value = storage.read(session.getPluginId(), key);
                    result.put("found", value != null);
                    if (value != null) result.put("value", StrictJsonParser.parse(value));
                }
                callback.onResult(result);
                return;
            }
            if ("storage.plugin.write".equals(capabilityId)) {
                requireKeys(payload, "key", "value");
                String key = requireString(payload.get("key"));
                String value = encode(payload.get("value"));
                synchronized (session) {
                    if (!session.isActive()) {
                        callback.onError("inactive-or-untrusted-session");
                        return;
                    }
                    storage.write(session.getPluginId(), key, value);
                }
                callback.onResult(Collections.<String, Object>singletonMap("saved", true));
                return;
            }
            callback.onError("capability-unavailable");
        } catch (Exception exception) {
            callback.onError("storage-operation-failed");
        }
    }

    private String requireToastMessage(Object value) throws IOException {
        if (!(value instanceof String)) throw new IOException("Toast message must be text");
        String message = ((String) value).trim();
        if (message.isEmpty() || message.length() > 120) {
            throw new IOException("Toast message length is invalid");
        }
        for (int index = 0; index < message.length(); index++) {
            if (Character.isISOControl(message.charAt(index))) {
                throw new IOException("Toast message contains control characters");
            }
        }
        return message;
    }


    private void showPanel(PluginSession session, String title, String message,
            PluginJavaScriptRuntime.CapabilityResultCallback callback) {
        Activity activity = hostActivity.get();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            callback.onError("host-ui-unavailable");
            return;
        }
        long now = System.currentTimeMillis();
        String pluginId = session.getPluginId();
        Long previous = LAST_PANEL.get(pluginId);
        if (previous != null && now - previous < 10_000L) {
            callback.onError("panel-rate-limited");
            return;
        }
        LAST_PANEL.put(pluginId, now);
        mainHandler.post(() -> {
            Activity currentActivity = hostActivity.get();
            if (!session.isActive()) {
                callback.onError("inactive-or-untrusted-session");
                return;
            }
            if (currentActivity == null || currentActivity.isFinishing()
                    || currentActivity.isDestroyed()) {
                callback.onError("host-ui-unavailable");
                return;
            }
            TextView body = new TextView(currentActivity);
            body.setText(title + "\n\n" + message);
            body.setTextColor(Color.rgb(225, 233, 246));
            body.setTextSize(14);
            new AlertDialog.Builder(currentActivity)
                    .setTitle("EXTENZA plugin · " + pluginId)
                    .setView(body)
                    .setPositiveButton("Close", (dialog, which) -> { })
                    .show();
            callback.onResult(Collections.<String, Object>singletonMap("shown", true));
        });
    }

    private void showToast(PluginSession session, String message,
            PluginJavaScriptRuntime.CapabilityResultCallback callback) {
        if (applicationContext == null) {
            callback.onError("notification-context-unavailable");
            return;
        }
        long now = System.currentTimeMillis();
        String pluginId = session.getPluginId();
        Long previous = LAST_TOAST.get(pluginId);
        if (previous != null && now - previous < 5000) {
            callback.onError("notification-rate-limited");
            return;
        }
        LAST_TOAST.put(pluginId, now);
        mainHandler.post(() -> {
            if (session.isActive()) {
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show();
            }
        });
        callback.onResult(Collections.<String, Object>singletonMap("shown", true));
    }

    private Map<String, Object> navigationResult(String rawUrl) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            URI uri = URI.create(rawUrl == null ? "" : rawUrl);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (host == null || !("http".equalsIgnoreCase(scheme)
                    || "https".equalsIgnoreCase(scheme))) {
                result.put("available", Boolean.FALSE);
                return result;
            }
            String origin = scheme.toLowerCase(java.util.Locale.ROOT) + "://"
                    + host.toLowerCase(java.util.Locale.ROOT);
            if (uri.getPort() != -1) origin += ":" + uri.getPort();
            result.put("available", Boolean.TRUE);
            result.put("origin", origin);
            result.put("secure", "https".equalsIgnoreCase(scheme));
        } catch (RuntimeException exception) {
            result.put("available", Boolean.FALSE);
        }
        return result;
    }

    private void requireKeys(Map<String, Object> payload, String... keys) throws IOException {
        if (payload == null || payload.size() != keys.length) {
            throw new IOException("Unexpected capability payload");
        }
        for (String key : keys) if (!payload.containsKey(key)) {
            throw new IOException("Missing capability payload field");
        }
    }

    private String requireString(Object value) throws IOException {
        if (!(value instanceof String) || ((String) value).isEmpty()
                || ((String) value).length() > 128) {
            throw new IOException("Invalid storage key");
        }
        return (String) value;
    }

    private String encode(Object value) throws IOException {
        StringBuilder output = new StringBuilder();
        append(output, value, 0);
        if (output.length() > 8192) throw new IOException("Storage value too large");
        return output.toString();
    }

    private void append(StringBuilder output, Object value, int depth) throws IOException {
        if (depth > 8 || output.length() > 8192) throw new IOException("Storage value too complex");
        if (value == null) { output.append("null"); return; }
        if (value instanceof Boolean || value instanceof java.math.BigDecimal) {
            output.append(value.toString()); return;
        }
        if (value instanceof String) {
            quote(output, (String) value); return;
        }
        if (value instanceof Map) {
            output.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> item : ((Map<?, ?>) value).entrySet()) {
                if (!(item.getKey() instanceof String)) throw new IOException("Invalid JSON object key");
                if (!first) output.append(',');
                first = false;
                quote(output, (String) item.getKey());
                output.append(':');
                append(output, item.getValue(), depth + 1);
            }
            output.append('}');
            return;
        }
        if (value instanceof java.util.List) {
            output.append('[');
            boolean first = true;
            for (Object item : (java.util.List<?>) value) {
                if (!first) output.append(',');
                first = false;
                append(output, item, depth + 1);
            }
            output.append(']');
            return;
        }
        throw new IOException("Unsupported JSON value");
    }

    private void quote(StringBuilder output, String value) throws IOException {
        if (value.length() > 8192) throw new IOException("String too large");
        output.append('"');
        for (int index = 0; index < value.length(); index++) {
            char c = value.charAt(index);
            switch (c) {
                case '"': output.append("\\\""); break;
                case '\\': output.append("\\\\"); break;
                case '\b': output.append("\\b"); break;
                case '\f': output.append("\\f"); break;
                case '\n': output.append("\\n"); break;
                case '\r': output.append("\\r"); break;
                case '\t': output.append("\\t"); break;
                default:
                    if (c < 0x20) output.append(String.format("\\u%04x", (int)c));
                    else if (Character.isHighSurrogate(c)) {
                        if (index + 1 >= value.length()
                                || !Character.isLowSurrogate(value.charAt(index + 1))) {
                            throw new IOException("Invalid Unicode");
                        }
                        output.append(c).append(value.charAt(++index));
                    } else if (Character.isLowSurrogate(c)) throw new IOException("Invalid Unicode");
                    else output.append(c);
            }
        }
        output.append('"');
    }
}
