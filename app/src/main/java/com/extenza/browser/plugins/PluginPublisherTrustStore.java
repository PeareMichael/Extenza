package com.extenza.browser.plugins;

import java.io.IOException;

/** Host-owned publisher key pins. Implementations must persist revocation tombstones. */
public interface PluginPublisherTrustStore {
    TrustedPublisherKey find(String publisherId, String keyFingerprint) throws IOException;

    /** Call only after the native UI has shown and the user confirmed the exact fingerprint. */
    void enroll(String publisherId, byte[] x509PublicKey, String confirmedFingerprint,
                long enrolledAtEpochMillis) throws IOException;

    /** Rotate an active key only with an old-key signature and explicit new fingerprint confirmation. */
    void rotate(String publisherId, String oldFingerprint, byte[] newX509PublicKey,
                String confirmedNewFingerprint, byte[] oldKeyAuthorization,
                long rotatedAtEpochMillis) throws IOException;

    /** User-initiated local revocation; does not require publisher cooperation. */
    void revoke(String publisherId, String keyFingerprint, long revokedAtEpochMillis)
            throws IOException;

    final class TrustedPublisherKey {
        public enum State { ACTIVE, REVOKED, ROTATED }
        private final String publisherId;
        private final String fingerprint;
        private final byte[] x509PublicKey;
        private final State state;

        public TrustedPublisherKey(String publisherId, String fingerprint,
                                   byte[] x509PublicKey, State state) {
            if (publisherId == null || fingerprint == null || x509PublicKey == null
                    || state == null) throw new IllegalArgumentException("Key fields are required");
            this.publisherId = publisherId;
            this.fingerprint = fingerprint;
            this.x509PublicKey = x509PublicKey.clone();
            this.state = state;
        }
        public String getPublisherId() { return publisherId; }
        public String getFingerprint() { return fingerprint; }
        public byte[] getX509PublicKey() { return x509PublicKey.clone(); }
        public State getState() { return state; }
    }
}
