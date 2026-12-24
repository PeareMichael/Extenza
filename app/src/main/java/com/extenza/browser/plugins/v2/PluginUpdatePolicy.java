package com.extenza.browser.plugins.v2;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Security policy for plugin replacement and rollback decisions.
 * This class never activates or executes a plugin. The caller must still
 * validate archive contents, publisher signature, compatibility and user consent.
 */
public final class PluginUpdatePolicy {
    private PluginUpdatePolicy() { }

    public static Decision evaluate(PluginManifestValidator.Manifest installed,
            String installedFingerprint, PluginManifestValidator.Manifest candidate,
            String candidateFingerprint, boolean rollbackRequested) {
        if (installed == null || candidate == null
                || installedFingerprint == null || candidateFingerprint == null) {
            return Decision.block("Both installed and candidate package identities are required.");
        }
        if (!installed.getId().equals(candidate.getId())) {
            return Decision.block("Plugin ID mismatch.");
        }
        if (!installed.getPublisherId().equals(candidate.getPublisherId())) {
            return Decision.block("Publisher identity mismatch.");
        }
        if (!installedFingerprint.matches("[0-9a-f]{64}")
                || !installedFingerprint.equals(candidateFingerprint)) {
            return Decision.block("Publisher key continuity is not established; signed key rotation is not supported.");
        }

        int precedence;
        try {
            precedence = PluginVersion.parse(candidate.getVersion())
                    .compareTo(PluginVersion.parse(installed.getVersion()));
        } catch (IllegalArgumentException exception) {
            return Decision.block("A package version is not valid Semantic Versioning.");
        }
        if (precedence == 0) return Decision.block("The candidate has the same SemVer precedence as the installed version.");
        if (precedence < 0 && !rollbackRequested) {
            return Decision.block("Downgrades are blocked unless the user explicitly selects rollback.");
        }
        if (precedence > 0 && rollbackRequested) {
            return Decision.block("Rollback target must have lower SemVer precedence.");
        }

        Set<String> oldCapabilities = new HashSet<>(installed.getCapabilities());
        Set<String> newCapabilities = new HashSet<>(candidate.getCapabilities());
        Set<String> added = new HashSet<>(newCapabilities);
        added.removeAll(oldCapabilities);
        Set<String> removed = new HashSet<>(oldCapabilities);
        removed.removeAll(newCapabilities);

        boolean schemaChanged = installed.getSettingsSchemaVersion()
                != candidate.getSettingsSchemaVersion();
        return new Decision(true, precedence < 0, added, removed, schemaChanged,
                precedence < 0
                        ? "Explicit rollback candidate; package remains disabled."
                        : "Update candidate; package remains disabled.");
    }

    public static final class Decision {
        private final boolean allowed;
        private final boolean rollback;
        private final Set<String> addedCapabilities;
        private final Set<String> removedCapabilities;
        private final boolean settingsSchemaChanged;
        private final String message;

        private Decision(boolean allowed, boolean rollback, Set<String> added,
                Set<String> removed, boolean schemaChanged, String message) {
            this.allowed = allowed;
            this.rollback = rollback;
            this.addedCapabilities = Collections.unmodifiableSet(new HashSet<>(added));
            this.removedCapabilities = Collections.unmodifiableSet(new HashSet<>(removed));
            this.settingsSchemaChanged = schemaChanged;
            this.message = message;
        }

        static Decision block(String message) {
            return new Decision(false, false, Collections.emptySet(),
                    Collections.emptySet(), false, message);
        }

        public boolean isAllowed() { return allowed; }
        public boolean isRollback() { return rollback; }
        public Set<String> getAddedCapabilities() { return addedCapabilities; }
        public Set<String> getRemovedCapabilities() { return removedCapabilities; }
        public boolean isSettingsSchemaChanged() { return settingsSchemaChanged; }
        public String getMessage() { return message; }
        public boolean requiresFreshCapabilityConsent() { return !addedCapabilities.isEmpty(); }
        public boolean requiresSettingsMigrationReview() { return settingsSchemaChanged; }
    }
}
