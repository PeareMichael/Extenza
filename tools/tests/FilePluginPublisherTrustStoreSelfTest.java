package com.extenza.browser.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Dependency-free persistence, tamper, key-rotation and revocation tests. */
public final class FilePluginPublisherTrustStoreSelfTest {
    private static int assertions;
    private static final long NOW = 1_900_000_000_000L;
    private static final PluginGrantIntegrity AUTH = new TestIntegrity("EXTENZA-PUBLISHER-TRUST-TEST-KEY");
    private static final PluginGrantIntegrity WRONG_AUTH = new TestIntegrity("EXTENZA-PUBLISHER-TRUST-WRONG-KEY");

    public static void main(String[] args) throws Exception {
        persistsEnrollmentAcrossInstances();
        rejectsUnconfirmedOrDuplicateEnrollment();
        rotatesOnlyWithOldKeyAuthorization();
        revocationPersistsAndCannotBeReenrolled();
        corruptionAndChangedMacKeyFailClosed();
        System.out.println("FilePluginPublisherTrustStore: " + assertions + " assertions passed");
    }

    private static void persistsEnrollmentAcrossInstances() throws Exception {
        Path dir = Files.createTempDirectory("extenza-publisher-persist-");
        try {
            KeyPair key = keyPair();
            String fingerprint = fingerprint(key);
            FilePluginPublisherTrustStore first = store(dir, AUTH);
            first.enroll("com.example.publisher", key.getPublic().getEncoded(), fingerprint, NOW);
            PluginPublisherTrustStore.TrustedPublisherKey loaded =
                    store(dir, AUTH).find("com.example.publisher", fingerprint);
            equal(PluginPublisherTrustStore.TrustedPublisherKey.State.ACTIVE, loaded.getState(), "persisted state");
            equal(fingerprint, loaded.getFingerprint(), "persisted fingerprint");
            equal(true, java.util.Arrays.equals(key.getPublic().getEncoded(),
                    loaded.getX509PublicKey()), "persisted public key");
            equal(null, first.find("com.example.publisher", repeat('0', 64)), "unknown key");
        } finally { deleteTree(dir); }
    }

    private static void rejectsUnconfirmedOrDuplicateEnrollment() throws Exception {
        Path dir = Files.createTempDirectory("extenza-publisher-enroll-");
        try {
            KeyPair key = keyPair();
            FilePluginPublisherTrustStore store = store(dir, AUTH);
            expectIo(() -> store.enroll("com.example.publisher", key.getPublic().getEncoded(),
                    repeat('0', 64), NOW), "fingerprint confirmation");
            store.enroll("com.example.publisher", key.getPublic().getEncoded(), fingerprint(key), NOW);
            expectIo(() -> store.enroll("com.example.publisher", key.getPublic().getEncoded(),
                    fingerprint(key), NOW + 1), "duplicate enrollment");
            expectIo(() -> store.enroll("bad publisher", key.getPublic().getEncoded(),
                    fingerprint(key), NOW), "invalid publisher id");
        } finally { deleteTree(dir); }
    }

    private static void rotatesOnlyWithOldKeyAuthorization() throws Exception {
        Path dir = Files.createTempDirectory("extenza-publisher-rotate-");
        try {
            KeyPair oldKey = keyPair(), newKey = keyPair();
            String oldFp = fingerprint(oldKey), newFp = fingerprint(newKey);
            FilePluginPublisherTrustStore store = store(dir, AUTH);
            store.enroll("com.example.publisher", oldKey.getPublic().getEncoded(), oldFp, NOW);
            expectIo(() -> store.rotate("com.example.publisher", oldFp, newKey.getPublic().getEncoded(),
                    newFp, new byte[]{1,2,3,4,5,6,7,8}, NOW + 1), "invalid rotation proof");
            byte[] payload = FilePluginPublisherTrustStore.rotationPayload(
                    "com.example.publisher", oldFp, newFp);
            Signature signer = Signature.getInstance("SHA256withECDSA");
            signer.initSign(oldKey.getPrivate());
            signer.update(payload);
            byte[] proof = signer.sign();
            store.rotate("com.example.publisher", oldFp, newKey.getPublic().getEncoded(),
                    newFp, proof, NOW + 1);
            equal(PluginPublisherTrustStore.TrustedPublisherKey.State.ROTATED,
                    store.find("com.example.publisher", oldFp).getState(), "old key rotated");
            equal(PluginPublisherTrustStore.TrustedPublisherKey.State.ACTIVE,
                    store.find("com.example.publisher", newFp).getState(), "new key active");
        } finally { deleteTree(dir); }
    }

    private static void revocationPersistsAndCannotBeReenrolled() throws Exception {
        Path dir = Files.createTempDirectory("extenza-publisher-revoke-");
        try {
            KeyPair key = keyPair();
            String fp = fingerprint(key);
            FilePluginPublisherTrustStore store = store(dir, AUTH);
            store.enroll("com.example.publisher", key.getPublic().getEncoded(), fp, NOW);
            store.revoke("com.example.publisher", fp, NOW + 2);
            equal(PluginPublisherTrustStore.TrustedPublisherKey.State.REVOKED,
                    store(dir, AUTH).find("com.example.publisher", fp).getState(), "revocation persists");
            expectIo(() -> store.enroll("com.example.publisher", key.getPublic().getEncoded(),
                    fp, NOW + 3), "revoked key cannot be re-enrolled");
        } finally { deleteTree(dir); }
    }

    private static void corruptionAndChangedMacKeyFailClosed() throws Exception {
        Path dir = Files.createTempDirectory("extenza-publisher-corrupt-");
        try {
            KeyPair key = keyPair();
            String fp = fingerprint(key);
            store(dir, AUTH).enroll("com.example.publisher", key.getPublic().getEncoded(), fp, NOW);
            expectIo(() -> store(dir, WRONG_AUTH).find("com.example.publisher", fp),
                    "changed HMAC key");
            Path path = dir.resolve("plugin-publisher-trust.dat");
            byte[] bytes = Files.readAllBytes(path);
            bytes[bytes.length - 4] ^= 1;
            Files.write(path, bytes);
            expectIo(() -> store(dir, AUTH).find("com.example.publisher", fp), "tampered store");
        } finally { deleteTree(dir); }
    }

    private static FilePluginPublisherTrustStore store(Path dir, PluginGrantIntegrity integrity)
            throws IOException {
        return new FilePluginPublisherTrustStore(dir.toFile(), integrity);
    }
    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }
    private static String fingerprint(KeyPair pair) throws IOException {
        return PluginPackageSignatureVerifier.fingerprint(pair.getPublic().getEncoded());
    }
    private static void expectIo(IoAction action, String label) throws Exception {
        assertions++;
        try { action.run(); throw new AssertionError(label + " must fail closed"); }
        catch (IOException expected) { }
    }
    private static void equal(Object expected, Object actual, String label) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
    private static String repeat(char value, int count) {
        StringBuilder out = new StringBuilder(count);
        for (int i = 0; i < count; i++) out.append(value);
        return out.toString();
    }
    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (java.util.stream.Stream<Path> paths = Files.walk(root)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try { Files.deleteIfExists(path); }
                catch (IOException exception) { throw new RuntimeException(exception); }
            });
        }
    }
    private interface IoAction { void run() throws Exception; }
    private static final class TestIntegrity implements PluginGrantIntegrity {
        private final byte[] key;
        TestIntegrity(String value) { key = value.getBytes(StandardCharsets.UTF_8); }
        @Override public byte[] sign(byte[] payload) throws IOException { return mac(payload); }
        @Override public boolean verify(byte[] payload, byte[] tag) throws IOException {
            return java.security.MessageDigest.isEqual(mac(payload), tag);
        }
        private byte[] mac(byte[] payload) throws IOException {
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(key, "HmacSHA256"));
                return mac.doFinal(payload);
            } catch (java.security.GeneralSecurityException exception) {
                throw new IOException(exception);
            }
        }
    }
}
