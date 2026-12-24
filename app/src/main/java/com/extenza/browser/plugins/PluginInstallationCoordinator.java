package com.extenza.browser.plugins;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

/**
 * Source-independent admission boundary for plugin installation.
 *
 * ZIP import, GitHub downloads and future catalogue adapters must submit a
 * private staged archive here. This coordinator owns structural validation and signed/unsigned
 * personal-use admission; the package store performs the final atomic install. It never enables or executes a plugin.
 */
public final class PluginInstallationCoordinator {
    private final PluginPackageValidator validator;
    private final PluginPackageSignatureVerifier signatureVerifier;
    private final PluginPackageStore packageStore;

    public PluginInstallationCoordinator(PluginPackageValidator validator,
                                          PluginPackageSignatureVerifier signatureVerifier,
                                          PluginPackageStore packageStore) {
        if (validator == null || signatureVerifier == null || packageStore == null) {
            throw new IllegalArgumentException("Installation services are required");
        }
        this.validator = validator;
        this.signatureVerifier = signatureVerifier;
        this.packageStore = packageStore;
    }

    /**
     * Validates a source-neutral staged candidate. UNKNOWN_PUBLISHER means
     * the package signature is cryptographically valid but its key still
     * requires explicit user review. Every other non-verified state fails closed.
     */
    public Admission inspect(File candidate) throws IOException,
            PluginPackageValidator.ValidationException {
        if (candidate == null || !candidate.isFile()
                || Files.isSymbolicLink(candidate.toPath())) {
            throw new IOException("A regular staged plugin archive is required");
        }
        if (candidate.length() < 1
                || candidate.length() > PluginPackageValidator.MAX_ARCHIVE_BYTES) {
            throw new IOException("Plugin archive is empty or exceeds the 20 MiB limit");
        }
        final PluginPackageValidator.Result validated;
        try (InputStream input = new FileInputStream(candidate)) {
            validated = validator.validate(input);
        }
        if (!validated.hasSignature()) {
            return new Admission(validated, AdmissionStatus.PERSONAL_USE_UNSIGNED);
        }
        PluginPackageSignatureVerifier.Result verification = signatureVerifier.verify(validated);
        if (verification.isVerified()) {
            return new Admission(validated, AdmissionStatus.TRUSTED);
        }
        if (verification.getStatus() == PluginPackageSignatureVerifier.Status.UNKNOWN_KEY) {
            return new Admission(validated, AdmissionStatus.UNKNOWN_PUBLISHER);
        }
        throw new IOException("Publisher signature rejected: " + verification.getStatus());
    }

    /** Final admission gate. Installation remains disabled and non-executable. */
    public PluginPackageStore.InstalledPlugin installAccepted(File candidate) throws IOException,
            PluginPackageValidator.ValidationException {
        return packageStore.installPersonalUse(candidate, signatureVerifier);
    }

    public enum AdmissionStatus {
        TRUSTED,
        PERSONAL_USE_UNSIGNED,
        UNKNOWN_PUBLISHER
    }

    public static final class Admission {
        private final PluginPackageValidator.Result validatedPackage;
        private final AdmissionStatus status;

        private Admission(PluginPackageValidator.Result validatedPackage,
                          AdmissionStatus status) {
            this.validatedPackage = validatedPackage;
            this.status = status;
        }

        public PluginPackageValidator.Result getValidatedPackage() {
            return validatedPackage;
        }

        public AdmissionStatus getStatus() {
            return status;
        }
    }
}
