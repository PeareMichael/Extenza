package com.extenza.browser.plugins.v2;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * A publisher key admitted by an explicit local trust decision.
 *
 * This object must only be created by the trust-management flow after the
 * user has reviewed and accepted the publisher fingerprint. A key included
 * in a downloaded plugin package or fetched from GitHub is never trusted
 * merely because it is present.
 */
public final class TrustedPublisherKey {
    private final String publisherId;
    private final byte[] rawPublicKey;
    private final String fingerprint;

    private TrustedPublisherKey(String publisherId, byte[] rawPublicKey) {
        this.publisherId = publisherId;
        this.rawPublicKey = rawPublicKey.clone();
        this.fingerprint = sha256Hex(rawPublicKey);
    }

    /**
     * Call only after the user explicitly approves this publisher key in the
     * local trust UI. Persistence and approval UI belong to the trust store.
     */
    /** Creates an untrusted candidate for display and fingerprint review. */
    public static TrustedPublisherKey candidateForFingerprintReview(
            String publisherId, byte[] rawEd25519PublicKey) {
        if (publisherId == null || publisherId.trim().isEmpty()
                || !publisherId.equals(publisherId.trim())) {
            throw new IllegalArgumentException("A valid publisher ID is required.");
        }
        if (rawEd25519PublicKey == null || rawEd25519PublicKey.length != 32) {
            throw new IllegalArgumentException("Ed25519 public keys must be exactly 32 bytes.");
        }
        return new TrustedPublisherKey(publisherId, rawEd25519PublicKey);
    }

    /** Call only after the user has reviewed and approved the exact fingerprint. */
    public static TrustedPublisherKey acceptAfterExplicitUserApproval(
            String publisherId, byte[] rawEd25519PublicKey) {
        return candidateForFingerprintReview(publisherId, rawEd25519PublicKey);
    }

    static TrustedPublisherKey restorePreviouslyApproved(String publisherId, byte[] rawKey,
            String expectedFingerprint) {
        TrustedPublisherKey restored = acceptAfterExplicitUserApproval(publisherId, rawKey);
        if (expectedFingerprint == null || !restored.fingerprint.equalsIgnoreCase(expectedFingerprint)) {
            throw new IllegalArgumentException("Stored publisher fingerprint does not match its key.");
        }
        return restored;
    }

    public String getPublisherId() { return publisherId; }
    public byte[] getRawPublicKey() { return rawPublicKey.clone(); }
    public String getFingerprint() { return fingerprint; }

    private static String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
