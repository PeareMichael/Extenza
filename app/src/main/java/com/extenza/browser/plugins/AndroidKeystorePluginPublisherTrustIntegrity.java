package com.extenza.browser.plugins;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.MessageDigest;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;

/**
 * Domain-separated HMAC-SHA-256 key for the publisher trust database.
 * The key is deliberately distinct from the plugin-grant database key.
 * Verification never creates a missing key: lost trust state fails closed.
 */
public final class AndroidKeystorePluginPublisherTrustIntegrity implements PluginGrantIntegrity {
    private static final String KEY_ALIAS =
            "com.extenza.browser.plugin-publisher-trust.hmac.v1";
    private static final Object KEY_LOCK = new Object();

    @Override public byte[] sign(byte[] payload) throws IOException {
        if (payload == null) throw new IOException("Publisher trust payload is missing");
        return calculate(payload, getKey(true));
    }

    @Override public boolean verify(byte[] payload, byte[] authenticationTag)
            throws IOException {
        if (payload == null || authenticationTag == null || authenticationTag.length != 32) {
            return false;
        }
        return MessageDigest.isEqual(calculate(payload, getKey(false)), authenticationTag);
    }

    private SecretKey getKey(boolean createIfMissing) throws IOException {
        synchronized (KEY_LOCK) {
            try {
                KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
                keyStore.load(null);
                if (keyStore.containsAlias(KEY_ALIAS)) {
                    Key key = keyStore.getKey(KEY_ALIAS, null);
                    if (!(key instanceof SecretKey)) {
                        throw new IOException("Publisher trust authentication key is invalid");
                    }
                    return (SecretKey) key;
                }
                if (!createIfMissing) {
                    throw new IOException("Publisher trust authentication key is missing");
                }
                KeyGenerator generator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore");
                KeyGenParameterSpec parameters = new KeyGenParameterSpec.Builder(
                        KEY_ALIAS, KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                        .setDigests(KeyProperties.DIGEST_SHA256)
                        .build();
                generator.init(parameters);
                return generator.generateKey();
            } catch (IOException exception) {
                throw exception;
            } catch (GeneralSecurityException exception) {
                throw new IOException("Publisher trust authentication key is unavailable",
                        exception);
            }
        }
    }

    private byte[] calculate(byte[] payload, SecretKey key) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(payload);
        } catch (GeneralSecurityException exception) {
            throw new IOException("Publisher trust authentication failed", exception);
        }
    }
}
