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
    private final boolean publisherVerified;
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
        publisherVerified = false;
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

    /**
     * Creates a runnable session only for a package whose signature currently
     * verifies against an active enrolled publisher key.
     */
    public PluginSession(PluginPackageValidator.Result validatedPackage,
                         PluginPackageSignatureVerifier verifier, boolean enabled) {
        if (validatedPackage == null || verifier == null) {
            throw new IllegalArgumentException("Validated package and signature verifier are required");
        }
        PluginPackageSignatureVerifier.Result verification = verifier.verify(validatedPackage);
        if (!verification.isVerified()) {
            throw new IllegalArgumentException("Trusted publisher signature required: "
                    + verification.getStatus().name());
        }
        pluginId = validatedPackage.getPluginId();
        pluginVersion = validatedPackage.getVersion();
        Map<String, Integer> declarations = new HashMap<>();
        for (PluginPackageValidator.CapabilityRequest request : validatedPackage.getCapabilities()) {
            declarations.put(request.getId(), request.getVersion());
        }
        declaredCapabilities = Collections.unmodifiableMap(declarations);
        publisherVerified = true;
        state = enabled ? State.ACTIVE : State.DISABLED;
    }

    public boolean isPublisherVerified() { return publisherVerified; }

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
