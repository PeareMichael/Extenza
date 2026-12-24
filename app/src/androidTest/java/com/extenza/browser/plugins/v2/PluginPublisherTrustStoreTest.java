package com.extenza.browser.plugins.v2;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

import java.security.SecureRandom;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;

@RunWith(AndroidJUnit4.class)
public final class PluginPublisherTrustStoreTest {
    private static android.content.Context targetContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
    @Test
    public void testTrustPersistsAndCanBeRevoked() throws Exception {
        String publisherId = "trust-test-" + System.nanoTime();
        Ed25519PrivateKeyParameters pair = new Ed25519PrivateKeyParameters(new SecureRandom());
        TrustedPublisherKey approved = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisherId, rawPublicKey(pair));
        assertTrue(PluginPublisherTrustStore.trustAfterExplicitApproval(targetContext(), approved));

        TrustedPublisherKey restored = PluginPublisherTrustStore.findTrustedPublisher(
                targetContext(), publisherId);
        assertNotNull(restored);
        assertEquals(approved.getFingerprint(), restored.getFingerprint());
        assertTrue(PluginPublisherTrustStore.revokePublisher(targetContext(), publisherId));
        assertNull(PluginPublisherTrustStore.findTrustedPublisher(targetContext(), publisherId));
        assertTrue(PluginPublisherTrustStore.isPublisherKeyRevoked(
                targetContext(), publisherId, approved.getFingerprint()));
        assertFalse(PluginPublisherTrustStore.trustAfterExplicitApproval(targetContext(), approved));
        assertTrue(PluginPublisherTrustStore.replaceAfterExplicitReTrust(targetContext(), approved));
        assertNotNull(PluginPublisherTrustStore.findTrustedPublisher(targetContext(), publisherId));
    }

    @Test
    public void testDifferentKeyCannotReplaceAnActivePublisherPin() throws Exception {
        String publisherId = "rotation-test-" + System.nanoTime();
        Ed25519PrivateKeyParameters first = new Ed25519PrivateKeyParameters(new SecureRandom());
        Ed25519PrivateKeyParameters second = new Ed25519PrivateKeyParameters(new SecureRandom());
        TrustedPublisherKey original = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisherId, rawPublicKey(first));
        TrustedPublisherKey replacement = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisherId, rawPublicKey(second));
        try {
            assertTrue(PluginPublisherTrustStore.trustAfterExplicitApproval(targetContext(), original));
            assertFalse(PluginPublisherTrustStore.trustAfterExplicitApproval(targetContext(), replacement));
            assertFalse(PluginPublisherTrustStore.replaceAfterExplicitReTrust(targetContext(), replacement));
            assertEquals(original.getFingerprint(),
                    PluginPublisherTrustStore.findTrustedPublisher(targetContext(), publisherId).getFingerprint());
        } finally {
            PluginPublisherTrustStore.revokePublisher(targetContext(), publisherId);
        }
    }

    private static byte[] rawPublicKey(Ed25519PrivateKeyParameters pair) {
        return pair.generatePublicKey().getEncoded();
    }
}
