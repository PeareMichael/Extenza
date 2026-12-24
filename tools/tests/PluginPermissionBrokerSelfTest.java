package com.extenza.browser.plugins;

import java.util.HashMap;
import java.util.Map;

/** Dependency-free authorization tests for the host permission broker. */
public final class PluginPermissionBrokerSelfTest {
    private static final long NOW = 1_900_000_000_000L;
    private static final PluginCapabilityRegistry REGISTRY = new PluginCapabilityRegistry();
    private static final PluginPackageValidator.Result PACKAGE;

    static {
        try {
            PACKAGE = PluginPackageValidatorSelfTest.validatedSample();
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static int assertions;

    public static void main(String[] args) throws Exception {
        allowsAnExactDeclaredAndGrantedCapability();
        deniesUndeclaredAndUnknownCapabilities();
        deniesUndeclaredNativePanelCapability();
        deniesMissingAndExplicitlyDeniedGrants();
        deniesExpiredAndMalformedGrants();
        deniesInactiveSessions();
        failsClosedWhenGrantStorageIsUnavailable();
        revocationBlocksTheNextOperation();
        requiresExplicitTrustBeforeSessionCreation();
        unsignedExplicitAdmissionRemainsExecutionEligible();
        System.out.println("PluginPermissionBroker: " + assertions + " assertions passed");
    }

    private static void allowsAnExactDeclaredAndGrantedCapability() {
        PluginSession session = activeSession();
        MemoryStore store = new MemoryStore();
        store.save(grant(session, PluginGrant.Decision.GRANTED,
                PluginCapabilityRegistry.Scope.CURRENT_SESSION, NOW - 1000, 0, 1));
        PluginPermissionBroker.AuthorizationResult result = broker(store).authorize(
                session, "browser.navigation.read", 1, false, NOW);
        equal(true, result.isAllowed(), "valid grant allowed");
        equal(PluginPermissionBroker.Code.ALLOWED, result.getCode(), "allowed code");
    }

    private static void deniesUndeclaredAndUnknownCapabilities() {
        PluginSession session = activeSession();
        PluginPermissionBroker.AuthorizationResult undeclared = broker(new MemoryStore())
                .authorize(session, "storage.plugin.write", 1, false, NOW);
        equal(PluginPermissionBroker.Code.CAPABILITY_NOT_DECLARED,
                undeclared.getCode(), "undeclared capability denied");
        PluginPermissionBroker.AuthorizationResult unknown = broker(new MemoryStore())
                .authorize(session, "browser.cookies.read", 1, false, NOW);
        equal(PluginPermissionBroker.Code.UNKNOWN_CAPABILITY,
                unknown.getCode(), "unknown capability denied");
    }

    private static void deniesUndeclaredNativePanelCapability() {
        PluginSession session = activeSession();
        equal(true, REGISTRY.supports("ui.panel.show", 1), "native panel API is registered");
        equal(PluginPermissionBroker.Code.CAPABILITY_NOT_DECLARED,
                broker(new MemoryStore()).authorize(session, "ui.panel.show", 1,
                        false, NOW).getCode(), "native panel requires manifest declaration");
    }

    private static void deniesMissingAndExplicitlyDeniedGrants() {
        PluginSession session = activeSession();
        PluginPermissionBroker.AuthorizationResult missing = broker(new MemoryStore())
                .authorize(session, "browser.navigation.read", 1, false, NOW);
        equal(PluginPermissionBroker.Code.GRANT_MISSING, missing.getCode(), "missing grant denied");

        MemoryStore store = new MemoryStore();
        store.save(grant(session, PluginGrant.Decision.DENIED,
                PluginCapabilityRegistry.Scope.CURRENT_SESSION, NOW - 1000, 0, 1));
        PluginPermissionBroker.AuthorizationResult denied = broker(store).authorize(
                session, "browser.navigation.read", 1, false, NOW);
        equal(PluginPermissionBroker.Code.PERMISSION_DENIED, denied.getCode(),
                "explicit denial enforced");
    }

    private static void deniesExpiredAndMalformedGrants() {
        PluginSession session = activeSession();
        MemoryStore expiredStore = new MemoryStore();
        expiredStore.save(grant(session, PluginGrant.Decision.GRANTED,
                PluginCapabilityRegistry.Scope.CURRENT_SESSION, NOW - 2000, NOW - 1, 1));
        equal(PluginPermissionBroker.Code.GRANT_EXPIRED,
                broker(expiredStore).authorize(session, "browser.navigation.read", 1,
                        false, NOW).getCode(), "expired grant denied");

        MemoryStore wrongScopeStore = new MemoryStore();
        wrongScopeStore.save(grant(session, PluginGrant.Decision.GRANTED,
                PluginCapabilityRegistry.Scope.PLUGIN_NAMESPACE, NOW - 1000, 0, 1));
        equal(PluginPermissionBroker.Code.INVALID_GRANT,
                broker(wrongScopeStore).authorize(session, "browser.navigation.read", 1,
                        false, NOW).getCode(), "wrong scope denied");

        MemoryStore futureGrantStore = new MemoryStore();
        futureGrantStore.save(grant(session, PluginGrant.Decision.GRANTED,
                PluginCapabilityRegistry.Scope.CURRENT_SESSION, NOW + 1, 0, 1));
        equal(PluginPermissionBroker.Code.INVALID_GRANT,
                broker(futureGrantStore).authorize(session, "browser.navigation.read", 1,
                        false, NOW).getCode(), "future grant timestamp denied");

        MemoryStore wrongPolicyStore = new MemoryStore();
        wrongPolicyStore.save(grant(session, PluginGrant.Decision.GRANTED,
                PluginCapabilityRegistry.Scope.CURRENT_SESSION, NOW - 1000, 0, 99));
        equal(PluginPermissionBroker.Code.INVALID_GRANT,
                broker(wrongPolicyStore).authorize(session, "browser.navigation.read", 1,
                        false, NOW).getCode(), "unknown grant policy denied");
    }

    private static void deniesInactiveSessions() {
        PluginSession session = activeSession();
        session.disable();
        equal(PluginPermissionBroker.Code.SESSION_INACTIVE,
                broker(new MemoryStore()).authorize(session, "browser.navigation.read", 1,
                        false, NOW).getCode(), "disabled session denied");
    }

    private static void failsClosedWhenGrantStorageIsUnavailable() {
        PluginSession session = activeSession();
        PluginGrantStore broken = new PluginGrantStore() {
            @Override
            public PluginGrant find(String pluginId, String pluginVersion,
                    String capabilityId, int capabilityVersion) throws Exception {
                throw new Exception("storage unavailable");
            }
            @Override public void save(PluginGrant grant) throws Exception {
                throw new Exception("storage unavailable");
            }
            @Override public void revoke(String pluginId, String pluginVersion,
                    String capabilityId, int capabilityVersion) throws Exception {
                throw new Exception("storage unavailable");
            }
        };
        equal(PluginPermissionBroker.Code.GRANT_STORE_UNAVAILABLE,
                broker(broken).authorize(session, "browser.navigation.read", 1,
                        false, NOW).getCode(), "store failure fails closed");
    }

    private static void revocationBlocksTheNextOperation() throws Exception {
        PluginSession session = activeSession();
        MemoryStore store = new MemoryStore();
        PluginGrant grant = grant(session, PluginGrant.Decision.GRANTED,
                PluginCapabilityRegistry.Scope.CURRENT_SESSION, NOW - 1000, 0, 1);
        store.save(grant);
        PluginPermissionBroker permissionBroker = broker(store);
        equal(true, permissionBroker.authorize(session, "browser.navigation.read", 1,
                false, NOW).isAllowed(), "grant initially works");
        store.revoke(session.getPluginId(), session.getPluginVersion(),
                "browser.navigation.read", 1);
        equal(PluginPermissionBroker.Code.GRANT_MISSING,
                permissionBroker.authorize(session, "browser.navigation.read", 1,
                        false, NOW).getCode(), "revocation immediately enforced");
    }

    private static void requiresExplicitTrustBeforeSessionCreation() {
        assertions++;
        try {
            new PluginSession(PACKAGE, false, true);
            throw new AssertionError("Unverified publisher must require explicit trust");
        } catch (IllegalArgumentException expected) {
            // Expected: unverified packages cannot create a runnable session by default.
        }
    }


    private static void unsignedExplicitAdmissionRemainsExecutionEligible() {
        PluginSession session = activeSession();
        equal(true, session.isExecutionAdmissionValid(),
                "explicitly admitted unsigned session remains eligible for capability handling");
        equal(true, session.isActive(),
                "explicitly admitted unsigned session is active");
    }

    private static PluginSession activeSession() {
        return new PluginSession(PACKAGE, true, true);
    }

    private static PluginPermissionBroker broker(PluginGrantStore store) {
        return new PluginPermissionBroker(REGISTRY, store);
    }

    private static PluginGrant grant(PluginSession session, PluginGrant.Decision decision,
            PluginCapabilityRegistry.Scope scope, long grantedAt, long expiresAt, int policy) {
        return new PluginGrant(session.getPluginId(), session.getPluginVersion(),
                "browser.navigation.read", 1, scope, decision, grantedAt, expiresAt, policy);
    }

    private static void equal(Object expected, Object actual, String message) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected <" + expected
                    + "> but was <" + actual + ">");
        }
    }

    private static final class MemoryStore implements PluginGrantStore {
        private final Map<String, PluginGrant> grants = new HashMap<>();

        @Override
        public PluginGrant find(String pluginId, String pluginVersion,
                String capabilityId, int capabilityVersion) {
            return grants.get(key(pluginId, pluginVersion, capabilityId, capabilityVersion));
        }

        @Override
        public void save(PluginGrant grant) {
            grants.put(key(grant.getPluginId(), grant.getPluginVersion(),
                    grant.getCapabilityId(), grant.getCapabilityVersion()), grant);
        }

        @Override
        public void revoke(String pluginId, String pluginVersion,
                String capabilityId, int capabilityVersion) {
            grants.remove(key(pluginId, pluginVersion, capabilityId, capabilityVersion));
        }

        private String key(String pluginId, String pluginVersion,
                String capabilityId, int capabilityVersion) {
            return pluginId + "|" + pluginVersion + "|" + capabilityId + "|" + capabilityVersion;
        }
    }
}
