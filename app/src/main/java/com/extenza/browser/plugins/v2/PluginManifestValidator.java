package com.extenza.browser.plugins.v2;

import com.extenza.browser.plugins.StrictJsonParser;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Strict validation for the first EXTENZA V2 plugin manifest schema.
 * This validates metadata only; package hashes and publisher signatures
 * must be checked independently before a package can be installed.
 */
public final class PluginManifestValidator {
    private static final Pattern PLUGIN_ID =
            Pattern.compile("[a-z][a-z0-9]*(?:[.-][a-z0-9]+)+(?:\\.[a-z][a-z0-9_-]*)+");
    private static final Pattern PUBLISHER_ID =
            Pattern.compile("[a-z][a-z0-9]*(?:[.-][a-z0-9]+)+(?:\\\\.[a-z][a-z0-9_-]*)+");
    private static final Pattern VERSION =
            Pattern.compile("(0|[1-9][0-9]*)\\\\.(0|[1-9][0-9]*)\\\\.(0|[1-9][0-9]*)(?:-[0-9A-Za-z.-]+)?");
    private static final Set<String> CAPABILITIES;
    private static final Set<String> KNOWN_FIELDS;

    static {
        Set<String> capabilities = new HashSet<>();
        Collections.addAll(capabilities,
                "browser.currentTab.read",
                "browser.tabs.open",
                "browser.navigation.request",
                "storage.plugin.read",
                "storage.plugin.write",
                "ui.action.register");
        CAPABILITIES = Collections.unmodifiableSet(capabilities);

        Set<String> fields = new HashSet<>();
        Collections.addAll(fields,
                "formatVersion", "pluginId", "name", "version",
                "publisherId", "publisherDisplayName",
                "minExtenzaApi", "maxExtenzaApi",
                "minAndroidSdk", "maxAndroidSdk",
                "entryPoint", "requestedCapabilities",
                "settingsSchemaVersion", "description");
        KNOWN_FIELDS = Collections.unmodifiableSet(fields);
    }

    public Manifest validate(String json, int currentExtenzaApi, int androidSdk)
            throws IOExceptionLike {
        if (json == null || json.length() > 64 * 1024) {
            throw new IOExceptionLike("Manifest is missing or exceeds 64 KiB.");
        }
        try {
            // Reject duplicate keys, ambiguous escapes and excessive nesting before org.json reads fields.
            StrictJsonParser.parse(json);
        } catch (StrictJsonParser.ParseException exception) {
            throw new IOExceptionLike("Manifest JSON is invalid or ambiguous.", exception);
        }
        try {
            JSONObject object = new JSONObject(json);
            for (java.util.Iterator<String> it = object.keys(); it.hasNext();) {
                String key = it.next();
                if (key.startsWith("!") && !KNOWN_FIELDS.contains(key)) {
                    throw new IOExceptionLike("Unknown critical manifest field: " + key);
                }
            }
            int format = object.getInt("formatVersion");
            if (format != 1) throw new IOExceptionLike("Unsupported plugin manifest format.");
            String id = required(object, "pluginId", 180);
            if (!PLUGIN_ID.matcher(id).matches()) throw new IOExceptionLike("Invalid plugin ID.");
            String name = required(object, "name", 80);
            String version = required(object, "version", 64);
            if (!VERSION.matcher(version).matches()) throw new IOExceptionLike("Invalid plugin version.");
            String publisherId = required(object, "publisherId", 180);
            if (!PUBLISHER_ID.matcher(publisherId).matches()) {
                throw new IOExceptionLike("Invalid publisher ID.");
            }
            String publisherName = required(object, "publisherDisplayName", 100);
            int minApi = object.getInt("minExtenzaApi");
            int maxApi = object.getInt("maxExtenzaApi");
            int minSdk = object.getInt("minAndroidSdk");
            int maxSdk = object.optInt("maxAndroidSdk", Integer.MAX_VALUE);
            int settingsSchema = object.getInt("settingsSchemaVersion");
            if (minApi < 1 || maxApi < minApi || currentExtenzaApi < minApi
                    || currentExtenzaApi > maxApi) {
                throw new IOExceptionLike("Plugin is incompatible with this EXTENZA API version.");
            }
            if (minSdk < 26 || maxSdk < minSdk || androidSdk < minSdk || androidSdk > maxSdk) {
                throw new IOExceptionLike("Plugin is incompatible with this Android version.");
            }
            if (settingsSchema < 1) throw new IOExceptionLike("Invalid settings schema version.");
            String entry = required(object, "entryPoint", 160);
            if (!"runtime/main.js".equals(entry)) {
                throw new IOExceptionLike("Unsupported plugin entry point.");
            }
            String description = object.optString("description", "");
            if (description.length() > 500) throw new IOExceptionLike("Description is too long.");
            JSONArray requested = object.getJSONArray("requestedCapabilities");
            if (requested.length() > CAPABILITIES.size()) {
                throw new IOExceptionLike("Too many requested capabilities.");
            }
            List<String> capabilities = new ArrayList<>();
            Set<String> unique = new HashSet<>();
            for (int i = 0; i < requested.length(); i++) {
                String capability = requested.getString(i);
                if (!CAPABILITIES.contains(capability)) {
                    throw new IOExceptionLike("Unsupported capability: " + capability);
                }
                if (!unique.add(capability)) {
                    throw new IOExceptionLike("Duplicate capability: " + capability);
                }
                capabilities.add(capability);
            }
            return new Manifest(id, name, version, publisherId, publisherName,
                    minApi, maxApi, minSdk, maxSdk, settingsSchema,
                    entry, description, capabilities);
        } catch (JSONException exception) {
            throw new IOExceptionLike("Malformed or incomplete plugin manifest.", exception);
        }
    }

    private static String required(JSONObject object, String key, int max)
            throws JSONException, IOExceptionLike {
        String value = object.getString(key);
        if (value == null || value.trim().isEmpty() || value.length() > max
                || !value.equals(value.trim())) {
            throw new IOExceptionLike("Invalid manifest field: " + key);
        }
        return value;
    }

    public static final class Manifest {
        private final String id, name, version, publisherId, publisherName;
        private final int minApi, maxApi, minSdk, maxSdk, settingsSchema;
        private final String entryPoint, description;
        private final List<String> capabilities;

        private Manifest(String id, String name, String version, String publisherId,
                String publisherName, int minApi, int maxApi, int minSdk, int maxSdk,
                int settingsSchema, String entryPoint, String description,
                List<String> capabilities) {
            this.id = id; this.name = name; this.version = version;
            this.publisherId = publisherId; this.publisherName = publisherName;
            this.minApi = minApi; this.maxApi = maxApi; this.minSdk = minSdk;
            this.maxSdk = maxSdk; this.settingsSchema = settingsSchema;
            this.entryPoint = entryPoint; this.description = description;
            this.capabilities = Collections.unmodifiableList(new ArrayList<>(capabilities));
        }
        public String getId() { return id; }
        public String getName() { return name; }
        public String getVersion() { return version; }
        public String getPublisherId() { return publisherId; }
        public String getPublisherName() { return publisherName; }
        public int getMinApi() { return minApi; }
        public int getMaxApi() { return maxApi; }
        public int getMinSdk() { return minSdk; }
        public int getMaxSdk() { return maxSdk; }
        public int getSettingsSchema() { return settingsSchema; }
        public String getEntryPoint() { return entryPoint; }
        public String getDescription() { return description; }
        public List<String> getCapabilities() { return capabilities; }
    }

    /** Checked validation error without coupling the schema helper to an IO layer. */
    public static final class IOExceptionLike extends Exception {
        public IOExceptionLike(String message) { super(message); }
        public IOExceptionLike(String message, Throwable cause) { super(message, cause); }
    }
}
