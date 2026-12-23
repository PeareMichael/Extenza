package com.extenza.browser.plugins;

/**
 * Native enforcement point for plugin capabilities.
 * Callers must supply a host-created PluginSession and a host-verified
 * user-gesture signal; never trust identity or gesture claims from plugin JSON.
 */
public final class PluginPermissionBroker {
    public static final int CURRENT_GRANT_POLICY_VERSION = 1;

    private final PluginCapabilityRegistry registry;
    private final PluginGrantStore grantStore;

    public PluginPermissionBroker(PluginCapabilityRegistry registry,
                                  PluginGrantStore grantStore) {
        if (registry == null || grantStore == null) {
            throw new IllegalArgumentException("Registry and grant store are required");
        }
        this.registry = registry;
        this.grantStore = grantStore;
    }

    public AuthorizationResult authorize(PluginSession session, String capabilityId,
                                          int capabilityVersion, boolean hostVerifiedUserGesture,
                                          long nowEpochMillis) {
        if (session == null) return denied(Code.INVALID_SESSION);
        if (!session.isActive()) return denied(Code.SESSION_INACTIVE);

        PluginCapabilityRegistry.Definition definition = registry.find(capabilityId);
        if (definition == null) return denied(Code.UNKNOWN_CAPABILITY);
        if (definition.getVersion() != capabilityVersion) {
            return denied(Code.UNSUPPORTED_CAPABILITY_VERSION);
        }
        if (!session.declares(capabilityId, capabilityVersion)) {
            return denied(Code.CAPABILITY_NOT_DECLARED);
        }
        if (definition.requiresUserGesture() && !hostVerifiedUserGesture) {
            return denied(Code.USER_GESTURE_REQUIRED);
        }

        final PluginGrant grant;
        try {
            grant = grantStore.find(session.getPluginId(), session.getPluginVersion(),
                    capabilityId, capabilityVersion);
        } catch (Exception exception) {
            return denied(Code.GRANT_STORE_UNAVAILABLE);
        }

        if (grant == null) return denied(Code.GRANT_MISSING);
        if (grant.getDecision() != PluginGrant.Decision.GRANTED) {
            return denied(Code.PERMISSION_DENIED);
        }
        if (!session.getPluginId().equals(grant.getPluginId())
                || !session.getPluginVersion().equals(grant.getPluginVersion())
                || !capabilityId.equals(grant.getCapabilityId())
                || capabilityVersion != grant.getCapabilityVersion()
                || grant.getScope() != definition.getScope()
                || grant.getGrantPolicyVersion() != CURRENT_GRANT_POLICY_VERSION
                || grant.getGrantedAtEpochMillis() < 0
                || grant.getGrantedAtEpochMillis() > nowEpochMillis
                || grant.getExpiresAtEpochMillis() < 0) {
            return denied(Code.INVALID_GRANT);
        }
        long expiry = grant.getExpiresAtEpochMillis();
        if (expiry != 0 && nowEpochMillis >= expiry) {
            return denied(Code.GRANT_EXPIRED);
        }
        return allowed();
    }

    private AuthorizationResult denied(Code code) {
        return new AuthorizationResult(false, code);
    }

    private AuthorizationResult allowed() {
        return new AuthorizationResult(true, Code.ALLOWED);
    }

    public enum Code {
        ALLOWED,
        INVALID_SESSION,
        SESSION_INACTIVE,
        UNKNOWN_CAPABILITY,
        UNSUPPORTED_CAPABILITY_VERSION,
        CAPABILITY_NOT_DECLARED,
        USER_GESTURE_REQUIRED,
        GRANT_STORE_UNAVAILABLE,
        GRANT_MISSING,
        PERMISSION_DENIED,
        GRANT_EXPIRED,
        INVALID_GRANT
    }

    public static final class AuthorizationResult {
        private final boolean allowed;
        private final Code code;

        AuthorizationResult(boolean allowed, Code code) {
            this.allowed = allowed;
            this.code = code;
        }

        public boolean isAllowed() { return allowed; }
        public Code getCode() { return code; }
    }
}
