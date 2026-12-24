package com.extenza.browser.plugins.v2;

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;

/**
 * Verifies detached Ed25519 signatures using Bouncy Castle's lightweight API.
 * This avoids dependence on the platform JCA Ed25519 provider (API 33+).
 * Publisher trust is supplied separately; package-supplied keys are never used.
 */
public final class PluginSignatureVerifier {
    public boolean isEd25519Available() {
        try {
            new Ed25519Signer();
            return true;
        } catch (LinkageError | RuntimeException exception) {
            return false;
        }
    }

    public VerificationResult verify(PluginArchiveValidator.ValidatedArchive archive,
            TrustedPublisherKey trustedKey) {
        if (archive == null) return VerificationResult.failure("Validated plugin archive is required.");
        if (trustedKey == null) return VerificationResult.failure("Publisher is not trusted on this device.");
        if (!trustedKey.getPublisherId().equals(archive.getManifest().getPublisherId())) {
            return VerificationResult.failure("The package publisher ID does not match the trusted key.");
        }
        byte[] signatureBytes = archive.getSignature();
        byte[] payload = archive.getSignaturePayload();
        if (signatureBytes.length != 64) {
            return VerificationResult.failure("Ed25519 signature has an invalid length.");
        }
        try {
            Ed25519PublicKeyParameters publicKey =
                    new Ed25519PublicKeyParameters(trustedKey.getRawPublicKey(), 0);
            Ed25519Signer verifier = new Ed25519Signer();
            verifier.init(false, publicKey);
            verifier.update(payload, 0, payload.length);
            if (!verifier.verifySignature(signatureBytes)) {
                return VerificationResult.failure("Publisher signature is invalid.");
            }
            return VerificationResult.success(trustedKey.getFingerprint());
        } catch (LinkageError | RuntimeException exception) {
            return VerificationResult.unavailable(
                    "Ed25519 verification library is unavailable on this device.");
        }
    }

    public static final class VerificationResult {
        private final boolean verified;
        private final boolean providerAvailable;
        private final String publisherFingerprint;
        private final String message;

        private VerificationResult(boolean verified, boolean providerAvailable,
                String publisherFingerprint, String message) {
            this.verified = verified;
            this.providerAvailable = providerAvailable;
            this.publisherFingerprint = publisherFingerprint;
            this.message = message;
        }

        private static VerificationResult success(String fingerprint) {
            return new VerificationResult(true, true, fingerprint, "Publisher signature verified.");
        }
        private static VerificationResult failure(String message) {
            return new VerificationResult(false, true, null, message);
        }
        private static VerificationResult unavailable(String message) {
            return new VerificationResult(false, false, null, message);
        }
        public boolean isVerified() { return verified; }
        public boolean isProviderAvailable() { return providerAvailable; }
        public String getPublisherFingerprint() { return publisherFingerprint; }
        public String getMessage() { return message; }
    }
}
