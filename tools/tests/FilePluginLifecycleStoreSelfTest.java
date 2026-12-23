package com.extenza.browser.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Dependency-free persistence, fail-closed, and cleanup tests for plugin lifecycle state. */
public final class FilePluginLifecycleStoreSelfTest {
    private static final long NOW = 1_900_000_000_000L;
    private static int assertions;
    private static final PluginGrantIntegrity AUTH =
            new TestIntegrity("EXTENZA-LIFECYCLE-TEST-KEY-ONE");
    private static final PluginGrantIntegrity WRONG_AUTH =
            new TestIntegrity("EXTENZA-LIFECYCLE-TEST-KEY-TWO");

    public static void main(String[] args) throws Exception {
        persistsEnablementAcrossInstances();
        disableRemovesEnablement();
        uninstallRemovesAllVersionsOnlyForTargetPlugin();
        invalidIdentitiesAreRejected();
        corruptAuthenticationFailsClosed();
        changedAuthenticationKeyFailsClosed();
        System.out.println("FilePluginLifecycleStore: " + assertions + " assertions passed");
    }

    private static void persistsEnablementAcrossInstances() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-persist-");
        try {
            FilePluginLifecycleStore first = store(directory, AUTH);
            first.setEnabled("com.example.reader", "1.2.0", true, NOW);
            equal(true, store(directory, AUTH).isEnabled("com.example.reader", "1.2.0"),
                    "enablement persists across store instances");
            equal(false, store(directory, AUTH).isEnabled("com.example.reader", "1.3.0"),
                    "other version remains disabled");
        } finally { deleteTree(directory); }
    }

    private static void disableRemovesEnablement() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-disable-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            lifecycle.setEnabled("com.example.reader", "1.2.0", true, NOW);
            lifecycle.setEnabled("com.example.reader", "1.2.0", false, NOW + 1);
            equal(false, lifecycle.isEnabled("com.example.reader", "1.2.0"),
                    "disable removes enabled state");
            equal(false, store(directory, AUTH).isEnabled("com.example.reader", "1.2.0"),
                    "disable persists across store instances");
        } finally { deleteTree(directory); }
    }

    private static void uninstallRemovesAllVersionsOnlyForTargetPlugin() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-remove-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            lifecycle.setEnabled("com.example.reader", "1.2.0", true, NOW);
            lifecycle.setEnabled("com.example.reader", "1.3.0", true, NOW + 1);
            lifecycle.setEnabled("com.example.other", "1.2.0", true, NOW + 2);
            lifecycle.removeAllForPlugin("com.example.reader");
            equal(false, lifecycle.isEnabled("com.example.reader", "1.2.0"),
                    "old version removed");
            equal(false, lifecycle.isEnabled("com.example.reader", "1.3.0"),
                    "new version removed");
            equal(true, lifecycle.isEnabled("com.example.other", "1.2.0"),
                    "unrelated plugin preserved");
        } finally { deleteTree(directory); }
    }

    private static void invalidIdentitiesAreRejected() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-invalid-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            expectIo(() -> lifecycle.setEnabled("../escape", "1.0.0", true, NOW),
                    "path traversal plugin ID");
            expectIo(() -> lifecycle.setEnabled("com.example.reader", "1.0", true, NOW),
                    "invalid semantic version");
            expectIo(() -> lifecycle.setEnabled("com.example.reader", "1.0.0", true, 0),
                    "invalid timestamp");
        } finally { deleteTree(directory); }
    }

    private static void corruptAuthenticationFailsClosed() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-corrupt-");
        try {
            FilePluginLifecycleStore lifecycle = store(directory, AUTH);
            lifecycle.setEnabled("com.example.reader", "1.2.0", true, NOW);
            Path path = directory.resolve("plugin-lifecycle.dat");
            byte[] bytes = Files.readAllBytes(path);
            bytes[bytes.length - 4] ^= 1;
            Files.write(path, bytes);
            expectIo(() -> lifecycle.isEnabled("com.example.reader", "1.2.0"),
                    "tampered lifecycle authentication tag");
        } finally { deleteTree(directory); }
    }

    private static void changedAuthenticationKeyFailsClosed() throws Exception {
        Path directory = Files.createTempDirectory("extenza-lifecycle-key-");
        try {
            store(directory, AUTH).setEnabled("com.example.reader", "1.2.0", true, NOW);
            expectIo(() -> store(directory, WRONG_AUTH).isEnabled("com.example.reader", "1.2.0"),
                    "changed lifecycle authentication key");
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
