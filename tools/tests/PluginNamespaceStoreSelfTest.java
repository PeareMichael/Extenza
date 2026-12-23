package com.extenza.browser.plugins;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PluginNamespaceStoreSelfTest {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("extenza-plugin-namespace-");
        try {
            PluginNamespaceStore store = new PluginNamespaceStore(root.toFile(), new TestIntegrity());
            store.write("com.example.alpha", "settings", "{\"theme\":\"dark\",\"count\":2}");
            store.write("com.example.beta", "settings", "{\"theme\":\"light\"}");
            equal("{\"theme\":\"dark\",\"count\":2}",
                    store.read("com.example.alpha", "settings"), "plugin value persists");
            equal("{\"theme\":\"light\"}",
                    store.read("com.example.beta", "settings"), "namespaces are isolated");
            store.write("com.example.alpha", "settings", "null");
            equal("null", store.read("com.example.alpha", "settings"), "JSON null is retained");
            store.remove("com.example.alpha", "settings");
            equal(null, store.read("com.example.alpha", "settings"), "remove deletes key");
            store.write("com.example.alpha", "private", "{\"owned\":true}");
            store.write("com.example.beta", "private", "{\"owned\":false}");
            store.clearPlugin("com.example.alpha");
            equal(null, store.read("com.example.alpha", "private"), "uninstall clears plugin data");
            equal("{\"owned\":false}", store.read("com.example.beta", "private"),
                    "uninstall preserves other plugin data");
            rejects(() -> store.write("com.example.alpha", "../escape", "true"),
                    "path-like keys rejected");
            rejects(() -> store.write("com.example.alpha", "invalid", "{bad}"),
                    "invalid JSON rejected");
            rejects(() -> store.write("com.example.alpha", "large", quote("x".repeat(9000))),
                    "oversized values rejected");
            store.write("com.example.alpha", "tamper", "{\"safe\":true}");
            Path record = root.resolve("com.example.alpha")
                    .resolve(java.util.HexFormat.of().formatHex(
                            java.security.MessageDigest.getInstance("SHA-256")
                                    .digest("tamper".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                            + ".json");
            byte[] changed = Files.readAllBytes(record);
            changed[0] = changed[0] == 'A' ? (byte) 'B' : (byte) 'A';
            Files.write(record, changed);
            rejects(() -> store.read("com.example.alpha", "tamper"),
                    "tampered storage record fails closed");
        } finally {
            deleteTree(root);
        }
        System.out.println("PluginNamespaceStoreSelfTest passed");
    }

    private static final class TestIntegrity implements PluginGrantIntegrity {
        private final byte[] key = "extenza-test-only-integrity-key".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        @Override public byte[] sign(byte[] payload) throws IOException {
            try {
                javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
                mac.init(new javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"));
                return mac.doFinal(payload);
            } catch (java.security.GeneralSecurityException exception) {
                throw new IOException(exception);
            }
        }
        @Override public boolean verify(byte[] payload, byte[] tag) throws IOException {
            return java.security.MessageDigest.isEqual(sign(payload), tag);
        }
    }
    private static String quote(String value) {
        return "\"" + value + "\"";
    }
    private static void equal(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected " + expected + " but got " + actual);
        }
    }
    private static void rejects(Throwing action, String message) throws Exception {
        try { action.run(); }
        catch (IOException expected) { return; }
        throw new AssertionError(message);
    }
    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (java.util.stream.Stream<Path> paths = Files.walk(root)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try { Files.deleteIfExists(path); } catch (IOException exception) {
                    throw new RuntimeException(exception);
                }
            });
        }
    }
    private interface Throwing { void run() throws Exception; }
}
