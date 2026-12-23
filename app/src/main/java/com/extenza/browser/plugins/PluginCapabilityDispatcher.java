package com.extenza.browser.plugins;

import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Allowlisted native implementation of the first versioned plugin capabilities. */
public final class PluginCapabilityDispatcher {
    private final PluginNamespaceStore namespaceStore;
    private final NavigationSnapshot navigationSnapshot;

    public PluginCapabilityDispatcher(PluginNamespaceStore namespaceStore,
                                      NavigationSnapshot navigationSnapshot) {
        if (namespaceStore == null || navigationSnapshot == null) {
            throw new IllegalArgumentException("Capability services are required");
        }
        this.namespaceStore = namespaceStore;
        this.navigationSnapshot = navigationSnapshot;
    }

    public void handle(PluginSession session, String capabilityId,
                       Map<String, Object> payload, ResultCallback callback) {
        if (session == null || !session.isActive() || !session.isPublisherVerified()
                || capabilityId == null || !session.declares(capabilityId, 1)
                || payload == null || callback == null) {
            fail(callback, "invalid-session");
            return;
        }
        try {
            Map<String, Object> result;
            switch (capabilityId == null ? "" : capabilityId) {
                case "browser.navigation.read":
                    requireEmpty(payload);
                    result = navigationResult(navigationSnapshot.currentUrl());
                    break;
                case "storage.plugin.read":
                    requireKeys(payload, "key");
                    String readKey = string(payload.get("key"), 64);
                    if (readKey == null) throw new IOException("Invalid storage key");
                    String value = namespaceStore.get(session.getPluginId(), readKey);
                    Map<String, Object> read = new LinkedHashMap<>();
                    read.put("value", value);
                    result = read;
                    break;
                case "storage.plugin.write":
                    requireKeys(payload, "key", "value");
                    String writeKey = string(payload.get("key"), 64);
                    String writeValue = string(payload.get("value"), 8192);
                    if (writeKey == null || writeValue == null) {
                        throw new IOException("Invalid storage key or value");
                    }
                    namespaceStore.put(session.getPluginId(), writeKey, writeValue);
                    result = Collections.singletonMap("saved", Boolean.TRUE);
                    break;
                default:
                    fail(callback, "unsupported-capability");
                    return;
            }
            callback.onResult(result);
        } catch (IOException | RuntimeException exception) {
            fail(callback, "operation-failed");
        }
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

    private void requireEmpty(Map<String, Object> payload) throws IOException {
        if (!payload.isEmpty()) throw new IOException("Unexpected capability payload");
    }

    private void requireKeys(Map<String, Object> payload, String... keys) throws IOException {
        if (payload.size() != keys.length) throw new IOException("Unexpected capability payload");
        for (String key : keys) if (!payload.containsKey(key)) {
            throw new IOException("Missing capability payload field");
        }
    }

    private String string(Object value, int maximum) {
        return value instanceof String && ((String) value).length() <= maximum
                ? (String) value : null;
    }

    private void fail(ResultCallback callback, String code) {
        if (callback != null) callback.onError(code);
    }

    public interface NavigationSnapshot {
        String currentUrl();
    }

    public interface ResultCallback {
        void onResult(Map<String, Object> result);
        void onError(String safeErrorCode);
    }
}
