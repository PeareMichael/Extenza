package com.extenza.browser.plugins;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

/**
 * Source-independent admission boundary for plugin installation.
 *
 * Structural validation is always required. Signed packages retain the
 * cryptographic publisher-verification path; unsigned packages are admitted
 * as explicitly unverified and must remain disabled until user enablement.
 * A package that contains signature material is never downgraded to unsigned.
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

    /** Validates a staged candidate without installing, enabling or executing it. */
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
            return new Admission(validated, AdmissionStatus.UNSIGNED_REVIEW_REQUIRED);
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

    /** Installs a verified package. Installation remains disabled and non-executable. */
    public PluginPackageStore.InstalledPlugin installTrusted(File candidate) throws IOException,
            PluginPackageValidator.ValidationException {
        Admission admission = inspect(candidate);
        if (admission.getStatus() != AdmissionStatus.TRUSTED) {
            throw new IOException("A currently trusted publisher signature is required");
        }
        return packageStore.installTrusted(candidate, signatureVerifier);
    }

    /**
     * Explicitly installs a structurally valid unsigned package. The store
     * revalidates the archive and records it as unverified and disabled.
     */
    public PluginPackageStore.InstalledPlugin installUnsigned(File candidate) throws IOException,
            PluginPackageValidator.ValidationException {
        Admission admission = inspect(candidate);
        if (admission.getStatus() != AdmissionStatus.UNSIGNED_REVIEW_REQUIRED) {
            throw new IOException("Only a package with no signature may use unsigned installation");
        }
        return packageStore.install(candidate);
    }

    public enum AdmissionStatus {
        TRUSTED,
        UNKNOWN_PUBLISHER,
        UNSIGNED_REVIEW_REQUIRED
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
