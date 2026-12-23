package com.extenza.browser.plugins;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.spec.ECGenParameterSpec;
import java.security.PrivateKey;

/** P-256 package signing with a non-exportable Android Keystore private key. */
public final class AndroidKeystorePluginPublisherSigner implements PluginPublisherSigner {
    private static final String KEY_ALIAS = "com.extenza.browser.local-plugin-publisher.p256.v1";
    private static final Object KEY_LOCK = new Object();

    @Override public byte[] getPublicKeyEncoded() throws IOException {
        synchronized (KEY_LOCK) {
            try {
                KeyStore store = loadOrCreate();
                Certificate certificate = store.getCertificate(KEY_ALIAS);
                if (certificate == null || certificate.getPublicKey() == null) {
                    throw new IOException("Local publisher public key is unavailable");
                }
                return certificate.getPublicKey().getEncoded().clone();
            } catch (IOException exception) {
                throw exception;
            } catch (GeneralSecurityException exception) {
                throw new IOException("Local publisher key is unavailable", exception);
            }
        }
    }

    @Override public byte[] sign(byte[] payload) throws IOException {
        if (payload == null || payload.length == 0 || payload.length > 1024 * 1024) {
            throw new IOException("Plugin signature payload is invalid");
        }
        synchronized (KEY_LOCK) {
            try {
                KeyStore store = loadOrCreate();
                Key key = store.getKey(KEY_ALIAS, null);
                if (!(key instanceof PrivateKey)) throw new IOException("Local publisher private key is unavailable");
                Signature signature = Signature.getInstance("SHA256withECDSA");
                signature.initSign((PrivateKey) key);
                signature.update(payload);
                return signature.sign();
            } catch (IOException exception) {
                throw exception;
            } catch (GeneralSecurityException exception) {
                throw new IOException("Local publisher signing failed", exception);
            }
        }
    }

    private KeyStore loadOrCreate() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) return store;
        KeyPairGenerator generator = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore");
        generator.initialize(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(false)
                .build());
        generator.generateKeyPair();
        store.load(null);
        if (!store.containsAlias(KEY_ALIAS)) throw new IOException("Local publisher key generation failed");
        return store;
    }
}
