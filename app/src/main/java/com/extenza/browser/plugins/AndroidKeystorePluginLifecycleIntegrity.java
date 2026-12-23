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

/** Dedicated Android Keystore HMAC key for plugin lifecycle state. */
public final class AndroidKeystorePluginLifecycleIntegrity implements PluginGrantIntegrity {
    private static final String KEY_ALIAS = "com.extenza.browser.plugin-lifecycle.hmac.v1";
    private static final Object KEY_LOCK = new Object();

    @Override public byte[] sign(byte[] payload) throws IOException {
        if (payload == null) throw new IOException("Lifecycle payload is missing");
        return calculate(payload, getKey(true));
    }

    @Override public boolean verify(byte[] payload, byte[] authenticationTag) throws IOException {
        if (payload == null || authenticationTag == null || authenticationTag.length != 32) return false;
        return MessageDigest.isEqual(calculate(payload, getKey(false)), authenticationTag);
    }

    private SecretKey getKey(boolean createIfMissing) throws IOException {
        synchronized (KEY_LOCK) {
            try {
                KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
                keyStore.load(null);
                if (keyStore.containsAlias(KEY_ALIAS)) {
                    Key key = keyStore.getKey(KEY_ALIAS, null);
                    if (!(key instanceof SecretKey)) throw new IOException("Lifecycle key is invalid");
                    return (SecretKey) key;
                }
                if (!createIfMissing) throw new IOException("Lifecycle authentication key is missing");
                KeyGenerator generator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore");
                generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                        KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                        .setDigests(KeyProperties.DIGEST_SHA256).build());
                return generator.generateKey();
            } catch (IOException exception) {
                throw exception;
            } catch (GeneralSecurityException exception) {
                throw new IOException("Lifecycle authentication key is unavailable", exception);
            }
        }
    }

    private byte[] calculate(byte[] payload, SecretKey key) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(payload);
        } catch (GeneralSecurityException exception) {
            throw new IOException("Lifecycle authentication failed", exception);
        }
    }
}
