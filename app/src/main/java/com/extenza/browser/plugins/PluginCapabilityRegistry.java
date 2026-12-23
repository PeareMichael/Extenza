package com.extenza.browser.plugins;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Native allowlist of capabilities that the first plugin API may request.
 * Definitions describe authority; they do not grant it.
 */
public final class PluginCapabilityRegistry {
    public enum Scope {
        CURRENT_SESSION,
        PLUGIN_NAMESPACE
    }

    public enum Risk {
        LOW,
        MEDIUM,
        HIGH
    }

    private final Map<String, Definition> definitions;

    public PluginCapabilityRegistry() {
        Map<String, Definition> values = new LinkedHashMap<>();
        register(values, new Definition("browser.navigation.read", 1,
                "Read limited current navigation metadata.",
                Scope.CURRENT_SESSION, Risk.LOW, false));
        register(values, new Definition("storage.plugin.read", 1,
                "Read this plugin's own namespaced data.",
                Scope.PLUGIN_NAMESPACE, Risk.LOW, false));
        register(values, new Definition("storage.plugin.write", 1,
                "Write this plugin's own namespaced data.",
                Scope.PLUGIN_NAMESPACE, Risk.MEDIUM, false));
        register(values, new Definition("ui.toast.show", 1,
                "Show a brief in-app status message while this plugin is active.",
                Scope.CURRENT_SESSION, Risk.LOW, false));
        register(values, new Definition("ui.panel.show", 1,
                "Show a bounded, host-rendered native information panel.",
                Scope.CURRENT_SESSION, Risk.MEDIUM, false));
        definitions = Collections.unmodifiableMap(values);
    }

    private void register(Map<String, Definition> values, Definition definition) {
        values.put(definition.id, definition);
    }

    public Definition find(String capabilityId) {
        return definitions.get(capabilityId);
    }

    public boolean supports(String capabilityId, int version) {
        Definition definition = find(capabilityId);
        return definition != null && definition.version == version;
    }

    public int size() {
        return definitions.size();
    }

    public Map<String, Definition> getDefinitions() {
        return definitions;
    }

    public static final class Definition {
        private final String id;
        private final int version;
        private final String purpose;
        private final Scope scope;
        private final Risk risk;
        private final boolean requiresUserGesture;

        Definition(String id, int version, String purpose,
                   Scope scope, Risk risk, boolean requiresUserGesture) {
            this.id = id;
            this.version = version;
            this.purpose = purpose;
            this.scope = scope;
            this.risk = risk;
            this.requiresUserGesture = requiresUserGesture;
        }

        public String getId() { return id; }
        public int getVersion() { return version; }
        public String getPurpose() { return purpose; }
        public Scope getScope() { return scope; }
        public Risk getRisk() { return risk; }
        public boolean requiresUserGesture() { return requiresUserGesture; }
    }
}
