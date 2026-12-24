package com.extenza.browser.plugins.v2;

import android.test.AndroidTestCase;

import java.security.SecureRandom;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;

public final class PluginPublisherTrustStoreTest extends AndroidTestCase {
    public void testTrustPersistsAndCanBeRevoked() throws Exception {
        String publisherId = "trust-test-" + System.nanoTime();
        Ed25519PrivateKeyParameters pair = new Ed25519PrivateKeyParameters(new SecureRandom());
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
        Ed25519PrivateKeyParameters first = new Ed25519PrivateKeyParameters(new SecureRandom());
        Ed25519PrivateKeyParameters second = new Ed25519PrivateKeyParameters(new SecureRandom());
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

    private static byte[] rawPublicKey(Ed25519PrivateKeyParameters pair) {
        return pair.generatePublicKey().getEncoded();
    }
}
