package com.extenza.browser.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Dependency-free persistence, identity binding, corruption, and cleanup tests. */
public final class FilePluginLifecycleStoreSelfTest {
    private static final long NOW = 1_900_000_000_000L;
    private static final String FINGERPRINT = repeat('a', 64);
    private static final String ARCHIVE_HASH = repeat('b', 64);
    private static int assertions;
    private static final PluginGrantIntegrity AUTH =
            new TestIntegrity("EXTENZA-LIFECYCLE-TEST-KEY-ONE");
    private static final PluginGrantIntegrity WRONG_AUTH =
            new TestIntegrity("EXTENZA-LIFECYCLE-TEST-KEY-TWO");

    public static void main(String[] args) throws Exception {
        persistsEnablementAndBindsPackageIdentity();
        disablePersistsAndCannotMoveTimestampBackwards();
        uninstallRemovesAllVersionsOnlyForTargetPlugin();
        publisherRevocationDisablesEveryMatchingPlugin();
        invalidIdentitiesAreRejected();
        corruptAuthenticationFailsClosed();
        changedAuthenticationKeyFailsClosed();
        System.out.println("FilePluginLifecycleStore: " + assertions + " assertions passed");
    }

    private static void persistsEnablementAndBindsPackageIdentity() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-persist-");
        try {
            FilePluginLifecycleStore first = store(directory, AUTH);
            first.setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW);
            PluginLifecycleStore.LifecycleRecord loaded =
                    store(directory, AUTH).find("com.example.reader", "1.2.0",
                            FINGERPRINT, ARCHIVE_HASH);
            equal(true, loaded != null && loaded.isEnabled(),
                    "enablement persists across store instances");
            equal(NOW, loaded.getChangedAtEpochMillis(), "enablement timestamp persists");
            equal(null, store(directory, AUTH).find("com.example.reader", "1.2.0",
                    repeat('c', 64), ARCHIVE_HASH), "publisher fingerprint mismatch is disabled");
            equal(null, store(directory, AUTH).find("com.example.reader", "1.2.0",
                    FINGERPRINT, repeat('d', 64)), "archive hash mismatch is disabled");
            equal(null, store(directory, AUTH).find("com.example.reader", "1.3.0",
                    FINGERPRINT, ARCHIVE_HASH), "other version remains disabled");
        } finally { deleteTree(directory); }
    }

    private static void disablePersistsAndCannotMoveTimestampBackwards() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-disable-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            lifecycle.setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW);
            lifecycle.setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, false, NOW + 1);
            PluginLifecycleStore.LifecycleRecord disabled = lifecycle.find(
                    "com.example.reader", "1.2.0", FINGERPRINT, ARCHIVE_HASH);
            equal(true, disabled != null && !disabled.isEnabled(),
                    "disable state persists");
            expectIo(() -> lifecycle.setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW - 1),
                    "lifecycle timestamp cannot move backwards");
        } finally { deleteTree(directory); }
    }

    private static void uninstallRemovesAllVersionsOnlyForTargetPlugin() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-remove-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            lifecycle.setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW);
            lifecycle.setEnabled("com.example.reader", "1.3.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW + 1);
            lifecycle.setEnabled("com.example.other", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW + 2);
            lifecycle.removeAllForPlugin("com.example.reader");
            equal(null, lifecycle.find("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH), "old version removed");
            equal(null, lifecycle.find("com.example.reader", "1.3.0",
                    FINGERPRINT, ARCHIVE_HASH), "new version removed");
            PluginLifecycleStore.LifecycleRecord other = lifecycle.find(
                    "com.example.other", "1.2.0", FINGERPRINT, ARCHIVE_HASH);
            equal(true, other != null && other.isEnabled(),
                    "unrelated plugin preserved");
        } finally { deleteTree(directory); }
    }

    private static void publisherRevocationDisablesEveryMatchingPlugin() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-revoke-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            lifecycle.setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW);
            lifecycle.setEnabled("com.example.writer", "2.0.0",
                    FINGERPRINT, repeat('c', 64), true, NOW + 1);
            lifecycle.setEnabled("com.example.other", "1.0.0",
                    repeat('d', 64), repeat('e', 64), true, NOW + 2);
            lifecycle.disableAllForPublisher(FINGERPRINT, NOW + 3);
            PluginLifecycleStore.LifecycleRecord reader = lifecycle.find(
                    "com.example.reader", "1.2.0", FINGERPRINT, ARCHIVE_HASH);
            PluginLifecycleStore.LifecycleRecord writer = lifecycle.find(
                    "com.example.writer", "2.0.0", FINGERPRINT, repeat('c', 64));
            PluginLifecycleStore.LifecycleRecord other = lifecycle.find(
                    "com.example.other", "1.0.0", repeat('d', 64), repeat('e', 64));
            equal(true, reader != null && !reader.isEnabled(),
                    "revocation disables first publisher package");
            equal(true, writer != null && !writer.isEnabled(),
                    "revocation disables second publisher package");
            equal(true, other != null && other.isEnabled(),
                    "revocation preserves unrelated publisher package");
        } finally { deleteTree(directory); }
    }

    private static void invalidIdentitiesAreRejected() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-invalid-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            expectIo(() -> lifecycle.setEnabled("../escape", "1.0.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW), "path traversal plugin ID");
            expectIo(() -> lifecycle.setEnabled("com.example.reader", "1.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW), "invalid semantic version");
            expectIo(() -> lifecycle.setEnabled("com.example.reader", "1.0.0",
                    repeat('x', 64), ARCHIVE_HASH, true, NOW), "invalid publisher fingerprint");
            expectIo(() -> lifecycle.setEnabled("com.example.reader", "1.0.0",
                    FINGERPRINT, "not-a-hash", true, NOW), "invalid archive hash");
            expectIo(() -> lifecycle.setEnabled("com.example.reader", "1.0.0",
                    FINGERPRINT, ARCHIVE_HASH, true, -1), "invalid timestamp");
        } finally { deleteTree(directory); }
    }

    private static void corruptAuthenticationFailsClosed() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-corrupt-");
        try {
            store(directory, AUTH).setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW);
            Path path = directory.resolve("plugin-lifecycle.dat");
            byte[] bytes = Files.readAllBytes(path);
            bytes[bytes.length - 4] ^= 1;
            Files.write(path, bytes);
            expectIo(() -> store(directory, AUTH).find("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH), "tampered lifecycle authentication tag");
        } finally { deleteTree(directory); }
    }

    private static void changedAuthenticationKeyFailsClosed() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-key-");
        try {
            store(directory, AUTH).setEnabled("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH, true, NOW);
            expectIo(() -> store(directory, WRONG_AUTH).find("com.example.reader", "1.2.0",
                    FINGERPRINT, ARCHIVE_HASH), "changed lifecycle authentication key");
        } finally { deleteTree(directory); }
    }

    private static FilePluginLifecycleStore store(Path directory,
                                                   PluginGrantIntegrity integrity)
            throws IOException {
        return new FilePluginLifecycleStore(directory.toFile(), integrity);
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
        StringBuilder result = new StringBuilder(count);
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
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
