package com.extenza.browser.plugins.v2;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/**
 * Verifies the detached Ed25519 signature of an already hash-checked archive.
 * Trust is supplied separately; a key shipped inside a package is never used.
 */
public final class PluginSignatureVerifier {
    /** Returns false on Android providers without Ed25519 support; never downgrades algorithms. */
    public boolean isEd25519Available() {
        try {
            KeyFactory.getInstance("Ed25519");
            Signature.getInstance("Ed25519");
            return true;
        } catch (GeneralSecurityException exception) {
            return false;
        }
    }

    // SubjectPublicKeyInfo prefix for an Ed25519 raw 32-byte public key.
    private static final byte[] ED25519_X509_PREFIX = new byte[] {
            0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00
    };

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
            byte[] encodedKey = new byte[ED25519_X509_PREFIX.length + 32];
            System.arraycopy(ED25519_X509_PREFIX, 0, encodedKey, 0, ED25519_X509_PREFIX.length);
            System.arraycopy(trustedKey.getRawPublicKey(), 0, encodedKey,
                    ED25519_X509_PREFIX.length, 32);
            PublicKey publicKey = KeyFactory.getInstance("Ed25519")
                    .generatePublic(new X509EncodedKeySpec(encodedKey));
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(publicKey);
            verifier.update(payload);
            if (!verifier.verify(signatureBytes)) {
                return VerificationResult.failure("Publisher signature is invalid.");
            }
            return VerificationResult.success(trustedKey.getFingerprint());
        } catch (GeneralSecurityException | RuntimeException exception) {
            return VerificationResult.unavailable(
                    "Ed25519 verification is unavailable on this Android security provider.");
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
