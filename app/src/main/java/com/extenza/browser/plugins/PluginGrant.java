package com.extenza.browser.plugins;

/** Immutable host-owned permission grant. Plugin code cannot construct or edit grants. */
public final class PluginGrant {
    public enum Decision {
        GRANTED,
        DENIED
    }

    private final String pluginId;
    private final String pluginVersion;
    private final String capabilityId;
    private final int capabilityVersion;
    private final PluginCapabilityRegistry.Scope scope;
    private final Decision decision;
    private final long grantedAtEpochMillis;
    private final long expiresAtEpochMillis;
    private final int grantPolicyVersion;

    PluginGrant(String pluginId, String pluginVersion, String capabilityId,
                int capabilityVersion, PluginCapabilityRegistry.Scope scope,
                Decision decision, long grantedAtEpochMillis,
                long expiresAtEpochMillis, int grantPolicyVersion) {
        this.pluginId = pluginId;
        this.pluginVersion = pluginVersion;
        this.capabilityId = capabilityId;
        this.capabilityVersion = capabilityVersion;
        this.scope = scope;
        this.decision = decision;
        this.grantedAtEpochMillis = grantedAtEpochMillis;
        this.expiresAtEpochMillis = expiresAtEpochMillis;
        this.grantPolicyVersion = grantPolicyVersion;
    }

    public String getPluginId() { return pluginId; }
    public String getPluginVersion() { return pluginVersion; }
    public String getCapabilityId() { return capabilityId; }
    public int getCapabilityVersion() { return capabilityVersion; }
    public PluginCapabilityRegistry.Scope getScope() { return scope; }
    public Decision getDecision() { return decision; }
    public long getGrantedAtEpochMillis() { return grantedAtEpochMillis; }
    public long getExpiresAtEpochMillis() { return expiresAtEpochMillis; }
    public int getGrantPolicyVersion() { return grantPolicyVersion; }
}
