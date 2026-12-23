package com.extenza.browser.plugins;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Host-created identity for one enabled plugin runtime session.
 * Plugin code never receives this Java object or supplies its identity.
 */
public final class PluginSession {
    public enum State {
        ACTIVE,
        DISABLED,
        STOPPED,
        QUARANTINED
    }

    private final String pluginId;
    private final String pluginVersion;
    private final Map<String, Integer> declaredCapabilities;
    private volatile State state;

    PluginSession(PluginPackageValidator.Result validatedPackage,
                  boolean explicitUnverifiedPublisherTrust,
                  boolean enabled) {
        if (validatedPackage == null) {
            throw new IllegalArgumentException("validatedPackage is required");
        }
        if (validatedPackage.requiresExplicitUserTrust()
                && !explicitUnverifiedPublisherTrust) {
            throw new IllegalArgumentException("Explicit publisher trust is required");
        }
        pluginId = validatedPackage.getPluginId();
        pluginVersion = validatedPackage.getVersion();
        Map<String, Integer> declarations = new HashMap<>();
        List<PluginPackageValidator.CapabilityRequest> requests =
                validatedPackage.getCapabilities();
        for (PluginPackageValidator.CapabilityRequest request : requests) {
            declarations.put(request.getId(), request.getVersion());
        }
        declaredCapabilities = Collections.unmodifiableMap(declarations);
        state = enabled ? State.ACTIVE : State.DISABLED;
    }

    public String getPluginId() {
        return pluginId;
    }

    public String getPluginVersion() {
        return pluginVersion;
    }

    public State getState() {
        return state;
    }

    public boolean isActive() {
        return state == State.ACTIVE;
    }

    boolean declares(String capabilityId, int version) {
        Integer declaredVersion = declaredCapabilities.get(capabilityId);
        return declaredVersion != null && declaredVersion == version;
    }

    void activate() {
        if (state == State.DISABLED || state == State.STOPPED) state = State.ACTIVE;
    }

    void disable() {
        state = State.DISABLED;
    }

    void stop() {
        state = State.STOPPED;
    }

    void quarantine() {
        state = State.QUARANTINED;
    }
}
