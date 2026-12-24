package com.extenza.browser.plugins;

import java.io.IOException;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;

/** Verifies signed packages and labels unsigned packages for personal-use acceptance only. */
public final class PluginPackageSignatureVerifier {
    private final PluginPublisherTrustStore trustStore;
    public PluginPackageSignatureVerifier(PluginPublisherTrustStore trustStore) {
        if (trustStore == null) throw new IllegalArgumentException("trustStore is required");
        this.trustStore = trustStore;
    }

    public Result verify(PluginPackageValidator.Result plugin) {
        if (plugin == null) return new Result(Status.INVALID_PACKAGE);
        if (!plugin.hasSignature()) return new Result(Status.PERSONAL_USE_UNSIGNED);
        final byte[] embedded;
        final PublicKey embeddedKey;
        try {
            embedded = plugin.getPublisherPublicKey();
            if (embedded == null
                    || !fingerprint(embedded).equals(plugin.getPublisherKeyFingerprint())) {
                return new Result(Status.KEY_FINGERPRINT_MISMATCH);
            }
            embeddedKey = KeyFactory.getInstance("EC")
                    .generatePublic(new X509EncodedKeySpec(embedded));
            if (!(embeddedKey instanceof ECPublicKey)
                    || !isP256((ECPublicKey) embeddedKey)) {
                return new Result(Status.UNSUPPORTED_KEY_CURVE);
            }
        } catch (GeneralSecurityException | IOException exception) {
            return new Result(Status.INVALID_PUBLIC_KEY);
        }

        final PluginPublisherTrustStore.TrustedPublisherKey trusted;
        try {
            trusted = trustStore.find(plugin.getPublisherId(), plugin.getPublisherKeyFingerprint());
        } catch (IOException exception) {
            return new Result(Status.TRUST_STORE_UNAVAILABLE);
        }
        if (trusted != null) {
            if (!plugin.getPublisherId().equals(trusted.getPublisherId())
                    || !plugin.getPublisherKeyFingerprint().equals(trusted.getFingerprint())
                    || !java.util.Arrays.equals(embedded, trusted.getX509PublicKey())) {
                return new Result(Status.KEY_IDENTITY_MISMATCH);
            }
            if (trusted.getState() == PluginPublisherTrustStore.TrustedPublisherKey.State.REVOKED) {
                return new Result(Status.REVOKED_KEY);
            }
            if (trusted.getState() != PluginPublisherTrustStore.TrustedPublisherKey.State.ACTIVE) {
                return new Result(Status.INACTIVE_KEY);
            }
        }

        try {
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initVerify(embeddedKey);
            signature.update(plugin.getSignaturePayload());
            if (!signature.verify(plugin.getSignatureBytes())) {
                return new Result(Status.INVALID_SIGNATURE);
            }
        } catch (GeneralSecurityException | IOException exception) {
            return new Result(Status.CRYPTO_UNAVAILABLE);
        }
        return new Result(trusted == null ? Status.UNKNOWN_KEY : Status.VERIFIED);
    }

    private boolean isP256(ECPublicKey key) throws GeneralSecurityException {
        AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
        parameters.init(new ECGenParameterSpec("secp256r1"));
        ECParameterSpec expected = parameters.getParameterSpec(ECParameterSpec.class);
        ECParameterSpec actual = key.getParams();
        return actual.getCurve().equals(expected.getCurve())
                && actual.getGenerator().equals(expected.getGenerator())
                && actual.getOrder().equals(expected.getOrder())
                && actual.getCofactor() == expected.getCofactor();
    }

    public static String fingerprint(byte[] x509PublicKey) throws IOException {
        if (x509PublicKey == null || x509PublicKey.length < 1 || x509PublicKey.length > 4096) {
            throw new IOException("Public key encoding is invalid");
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(x509PublicKey);
            StringBuilder out = new StringBuilder(64);
            for (byte b : hash) {
                out.append(Character.forDigit((b >>> 4) & 15, 16));
                out.append(Character.forDigit(b & 15, 16));
            }
            return out.toString();
        } catch (GeneralSecurityException exception) {
            throw new IOException("SHA-256 is unavailable", exception);
        }
    }

    public enum Status {
        VERIFIED, UNSIGNED, PERSONAL_USE_UNSIGNED, UNKNOWN_KEY, REVOKED_KEY, INACTIVE_KEY,
        INVALID_SIGNATURE, INVALID_PUBLIC_KEY, KEY_IDENTITY_MISMATCH, KEY_FINGERPRINT_MISMATCH,
        UNSUPPORTED_KEY_CURVE, TRUST_STORE_UNAVAILABLE, CRYPTO_UNAVAILABLE, INVALID_PACKAGE
    }
    public static final class Result {
        private final Status status;
        Result(Status status) { this.status = status; }
        public Status getStatus() { return status; }
        public boolean isVerified() { return status == Status.VERIFIED; }
        /** Accepted for personal-use installation only; not a cryptographic publisher verification. */
        public boolean isAcceptedForPersonalUse() {
            return status == Status.VERIFIED || status == Status.PERSONAL_USE_UNSIGNED;
        }
    }
}
