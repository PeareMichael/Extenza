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

/** Dedicated Android Keystore HMAC key for plugin namespace records. */
public final class AndroidKeystorePluginNamespaceIntegrity implements PluginGrantIntegrity {
    private static final String KEY_ALIAS = "com.extenza.browser.plugin-storage.hmac.v1";
    private static final Object LOCK = new Object();

    @Override public byte[] sign(byte[] payload) throws IOException {
        if (payload == null) throw new IOException("Plugin storage payload is missing");
        return calculate(payload, key(true));
    }

    @Override public boolean verify(byte[] payload, byte[] tag) throws IOException {
        if (payload == null || tag == null || tag.length != 32) return false;
        return MessageDigest.isEqual(calculate(payload, key(false)), tag);
    }

    private SecretKey key(boolean create) throws IOException {
        synchronized (LOCK) {
            try {
                KeyStore store = KeyStore.getInstance("AndroidKeyStore");
                store.load(null);
                if (store.containsAlias(KEY_ALIAS)) {
                    Key existing = store.getKey(KEY_ALIAS, null);
                    if (!(existing instanceof SecretKey)) throw new IOException("Storage HMAC key is invalid");
                    return (SecretKey) existing;
                }
                if (!create) throw new IOException("Storage HMAC key is missing");
                KeyGenerator generator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore");
                generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                        KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                        .setDigests(KeyProperties.DIGEST_SHA256).build());
                return generator.generateKey();
            } catch (IOException exception) {
                throw exception;
            } catch (GeneralSecurityException exception) {
                throw new IOException("Storage HMAC key is unavailable", exception);
            }
        }
    }

    private byte[] calculate(byte[] payload, SecretKey key) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(payload);
        } catch (GeneralSecurityException exception) {
            throw new IOException("Storage record authentication failed", exception);
        }
    }
}
