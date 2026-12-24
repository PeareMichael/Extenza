package com.extenza.browser.plugins;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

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
    private final PluginPackageValidator.Result signedPackage;
    private final PluginPackageSignatureVerifier signatureVerifier;
    private final String entryPath;
    private final long entrySize;
    private final String entrySha256;
    private volatile State state;

    PluginSession(PluginPackageValidator.Result validatedPackage,
                  boolean explicitUnverifiedPublisherTrust,
                  boolean enabled) {
        if (validatedPackage == null) {
            throw new IllegalArgumentException("validatedPackage is required");
        }
        if (validatedPackage.hasSignature()) {
            throw new IllegalArgumentException(
                    "Signed packages must use the live publisher-verification constructor");
        }
        if (validatedPackage.requiresExplicitUserTrust()
                && !explicitUnverifiedPublisherTrust) {
            throw new IllegalArgumentException("Explicit unsigned-package admission is required");
        }
        publisherVerified = false;
        signedPackage = null;
        signatureVerifier = null;
        pluginId = validatedPackage.getPluginId();
        pluginVersion = validatedPackage.getVersion();
        Map<String, Integer> declarations = new HashMap<>();
        List<PluginPackageValidator.CapabilityRequest> requests =
                validatedPackage.getCapabilities();
        for (PluginPackageValidator.CapabilityRequest request : requests) {
            declarations.put(request.getId(), request.getVersion());
        }
        declaredCapabilities = Collections.unmodifiableMap(declarations);
        PluginPackageValidator.FileRecord entry = findEntry(validatedPackage);
        entryPath = entry.getPath();
        entrySize = entry.getSize();
        entrySha256 = entry.getSha256();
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
        signedPackage = validatedPackage;
        signatureVerifier = verifier;
        pluginId = validatedPackage.getPluginId();
        pluginVersion = validatedPackage.getVersion();
        Map<String, Integer> declarations = new HashMap<>();
        for (PluginPackageValidator.CapabilityRequest request : validatedPackage.getCapabilities()) {
            declarations.put(request.getId(), request.getVersion());
        }
        declaredCapabilities = Collections.unmodifiableMap(declarations);
        PluginPackageValidator.FileRecord entry = findEntry(validatedPackage);
        entryPath = entry.getPath();
        entrySize = entry.getSize();
        entrySha256 = entry.getSha256();
        publisherVerified = true;
        state = enabled ? State.ACTIVE : State.DISABLED;
    }

    /**
     * True only for a session built from a structurally revalidated unsigned
     * package or a signed package whose publisher key remains trusted.
     */
    public boolean isExecutionAdmissionValid() {
        return signedPackage == null || isPublisherVerified();
    }

    /** Rechecks the live trust pin so revocation stops subsequent host calls. */
    public boolean isPublisherVerified() {
        return publisherVerified && signedPackage != null && signatureVerifier != null
                && signatureVerifier.verify(signedPackage).isVerified();
    }

    public String getEntryPath() { return entryPath; }

    boolean matchesSignedEntry(String source) {
        if (source == null || source.isEmpty()) return false;
        byte[] bytes = source.getBytes(StandardCharsets.UTF_8);
        if (bytes.length != entrySize) return false;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(64);
            for (byte value : digest) {
                hex.append(Character.forDigit((value >>> 4) & 15, 16));
                hex.append(Character.forDigit(value & 15, 16));
            }
            return entrySha256.equals(hex.toString());
        } catch (NoSuchAlgorithmException exception) {
            return false;
        }
    }

    private static PluginPackageValidator.FileRecord findEntry(
            PluginPackageValidator.Result validatedPackage) {
        for (PluginPackageValidator.FileRecord file : validatedPackage.getFiles()) {
            if (validatedPackage.getEntryPath().equals(file.getPath())) return file;
        }
        throw new IllegalArgumentException("Validated package entry is missing from inventory");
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

    synchronized void activate() {
        if (state == State.DISABLED || state == State.STOPPED) state = State.ACTIVE;
    }

    synchronized void disable() {
        state = State.DISABLED;
    }

    synchronized void stop() {
        state = State.STOPPED;
    }

    synchronized void quarantine() {
        state = State.QUARANTINED;
    }
}
