package com.extenza.browser.plugins.v2;

import android.test.AndroidTestCase;

import java.security.KeyPair;
import java.security.KeyPairGenerator;

public final class PluginPublisherTrustStoreTest extends AndroidTestCase {
    public void testTrustPersistsAndCanBeRevoked() throws Exception {
        String publisherId = "trust-test-" + System.nanoTime();
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        TrustedPublisherKey approved = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisherId, rawPublicKey(pair));
        assertTrue(PluginPublisherTrustStore.trustAfterExplicitApproval(getContext(), approved));

        TrustedPublisherKey restored = PluginPublisherTrustStore.findTrustedPublisher(
                getContext(), publisherId);
        assertNotNull(restored);
        assertEquals(approved.getFingerprint(), restored.getFingerprint());
        assertTrue(PluginPublisherTrustStore.revokePublisher(getContext(), publisherId));
        assertNull(PluginPublisherTrustStore.findTrustedPublisher(getContext(), publisherId));
    }

    public void testKeyReplacementRequiresSeparateRetrustPath() throws Exception {
        String publisherId = "rotation-test-" + System.nanoTime();
        KeyPair first = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        KeyPair second = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        TrustedPublisherKey original = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisherId, rawPublicKey(first));
        TrustedPublisherKey replacement = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisherId, rawPublicKey(second));
        try {
            assertTrue(PluginPublisherTrustStore.trustAfterExplicitApproval(getContext(), original));
            assertFalse(PluginPublisherTrustStore.trustAfterExplicitApproval(getContext(), replacement));
            assertTrue(PluginPublisherTrustStore.replaceAfterExplicitReTrust(getContext(), replacement));
            assertEquals(replacement.getFingerprint(),
                    PluginPublisherTrustStore.findTrustedPublisher(getContext(), publisherId).getFingerprint());
        } finally {
            PluginPublisherTrustStore.revokePublisher(getContext(), publisherId);
        }
    }

    private static byte[] rawPublicKey(KeyPair pair) {
        byte[] encoded = pair.getPublic().getEncoded();
        byte[] raw = new byte[32];
        System.arraycopy(encoded, encoded.length - raw.length, raw, 0, raw.length);
        return raw;
    }
}
