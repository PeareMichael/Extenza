package com.extenza.browser.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Dependency-free persistence, corruption, and revocation tests. */
public final class FilePluginGrantStoreSelfTest {
    private static final long NOW = 1_900_000_000_000L;
    private static final PluginCapabilityRegistry REGISTRY = new PluginCapabilityRegistry();
    private static final PluginPackageValidator.Result PACKAGE;

    static {
        try {
            PACKAGE = PluginPackageValidatorSelfTest.validatedSample();
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static int assertions;
    private static final PluginGrantIntegrity TEST_INTEGRITY =
            new TestIntegrity("EXTENZA-TEST-ONLY-KEY-ONE");
    private static final PluginGrantIntegrity WRONG_TEST_INTEGRITY =
            new TestIntegrity("EXTENZA-TEST-ONLY-KEY-TWO");

    public static void main(String[] args) throws Exception {
        persistsAndReloadsGrants();
        revocationIsVisibleAcrossStoreInstances();
        uninstallRevokesAllVersionsAndPreservesOtherPlugins();
        corruptStoreFailsClosedAndCanBeExplicitlyReset();
        duplicateJsonKeysInvalidateTheStore();
        unsupportedGrantRecordsInvalidateTheStore();
        tamperedAuthenticationTagFailsClosed();
        changedAuthenticationKeyFailsClosed();
        System.out.println("FilePluginGrantStore: " + assertions + " assertions passed");
    }

    private static void persistsAndReloadsGrants() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-persist-");
        try {
            FilePluginGrantStore first = new FilePluginGrantStore(directory.toFile(), REGISTRY, TEST_INTEGRITY);
            PluginSession session = session();
            PluginGrant grant = grant(session);
            first.save(grant);

            FilePluginGrantStore second = new FilePluginGrantStore(directory.toFile(), REGISTRY, TEST_INTEGRITY);
            PluginGrant loaded = second.find(session.getPluginId(), session.getPluginVersion(),
                    "browser.navigation.read", 1);
            equal(PluginGrant.Decision.GRANTED, loaded.getDecision(), "persisted decision");
            equal(PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                    loaded.getScope(), "persisted scope");
            equal(NOW - 1000, loaded.getGrantedAtEpochMillis(), "persisted timestamp");
        } finally {
            deleteTree(directory);
        }
    }

    private static void revocationIsVisibleAcrossStoreInstances() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-revoke-");
        try {
            FilePluginGrantStore first = new FilePluginGrantStore(directory.toFile(), REGISTRY, TEST_INTEGRITY);
            FilePluginGrantStore second = new FilePluginGrantStore(directory.toFile(), REGISTRY, TEST_INTEGRITY);
            PluginSession session = session();
            first.save(grant(session));
            equal(true, first.find(session.getPluginId(), session.getPluginVersion(),
                    "browser.navigation.read", 1) != null, "grant exists");
            second.revoke(session.getPluginId(), session.getPluginVersion(),
                    "browser.navigation.read", 1);
            equal(null, first.find(session.getPluginId(), session.getPluginVersion(),
                    "browser.navigation.read", 1), "revocation visible without cache");
        } finally {
            deleteTree(directory);
        }
    }

    private static void uninstallRevokesAllVersionsAndPreservesOtherPlugins() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-uninstall-");
        try {
            FilePluginGrantStore store = new FilePluginGrantStore(
                    directory.toFile(), REGISTRY, TEST_INTEGRITY);
            store.save(new PluginGrant("com.example.reading-tools", "1.2.0",
                    "browser.navigation.read", 1,
                    PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                    PluginGrant.Decision.GRANTED, NOW - 1000, 0, 1));
            store.save(new PluginGrant("com.example.reading-tools", "1.3.0",
                    "browser.navigation.read", 1,
                    PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                    PluginGrant.Decision.GRANTED, NOW - 1000, 0, 1));
            store.save(new PluginGrant("com.example.other-tools", "1.2.0",
                    "browser.navigation.read", 1,
                    PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                    PluginGrant.Decision.GRANTED, NOW - 1000, 0, 1));

            store.revokeAllForPlugin("com.example.reading-tools");
            equal(null, store.find("com.example.reading-tools", "1.2.0",
                    "browser.navigation.read", 1), "old version grant removed on uninstall");
            equal(null, store.find("com.example.reading-tools", "1.3.0",
                    "browser.navigation.read", 1), "new version grant removed on uninstall");
            equal(PluginGrant.Decision.GRANTED, store.find("com.example.other-tools", "1.2.0",
                    "browser.navigation.read", 1).getDecision(),
                    "unrelated plugin grant preserved");
        } finally {
            deleteTree(directory);
        }
    }

    private static void corruptStoreFailsClosedAndCanBeExplicitlyReset() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-corrupt-");
        try {
            Path file = directory.resolve("plugin-grants.json");
            Files.write(file, "{broken".getBytes(StandardCharsets.UTF_8));
            FilePluginGrantStore store = new FilePluginGrantStore(directory.toFile(), REGISTRY, TEST_INTEGRITY);
            assertions++;
            try {
                store.find("com.example.reading-tools", "1.2.0",
                        "browser.navigation.read", 1);
                throw new AssertionError("Corrupt grant store must fail closed");
            } catch (IOException expected) {
                // Expected: no grant is returned from corrupt state.
            }
            store.resetAfterCorruption();
            equal(null, store.find("com.example.reading-tools", "1.2.0",
                    "browser.navigation.read", 1), "reset store is empty");
        } finally {
            deleteTree(directory);
        }
    }

    private static void duplicateJsonKeysInvalidateTheStore() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-duplicate-");
        try {
            String payload = "{\"schemaVersion\":1,\"schemaVersion\":1,\"grants\":[]}";
            writeEnvelope(directory.resolve("plugin-grants.json"), payload, TEST_INTEGRITY);
            FilePluginGrantStore store = new FilePluginGrantStore(directory.toFile(), REGISTRY, TEST_INTEGRITY);
            assertions++;
            try {
                store.find("com.example.reading-tools", "1.2.0",
                        "browser.navigation.read", 1);
                throw new AssertionError("Duplicate keys must invalidate the grant store");
            } catch (IOException expected) {
                // Expected.
            }
        } finally {
            deleteTree(directory);
        }
    }

    private static void unsupportedGrantRecordsInvalidateTheStore() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-unsupported-");
        try {
            String json = "{\"schemaVersion\":1,\"grants\":[{"
                    + "\"pluginId\":\"com.example.reading-tools\","
                    + "\"pluginVersion\":\"1.2.0\","
                    + "\"capabilityId\":\"browser.cookies.read\","
                    + "\"capabilityVersion\":1,"
                    + "\"scope\":\"CURRENT_SESSION\","
                    + "\"decision\":\"GRANTED\","
                    + "\"grantedAt\":" + (NOW - 1000) + ","
                    + "\"expiresAt\":0,"
                    + "\"grantPolicyVersion\":1}]}";
            writeEnvelope(directory.resolve("plugin-grants.json"), json, TEST_INTEGRITY);
            FilePluginGrantStore store = new FilePluginGrantStore(directory.toFile(), REGISTRY, TEST_INTEGRITY);
            assertions++;
            try {
                store.find("com.example.reading-tools", "1.2.0",
                        "browser.navigation.read", 1);
                throw new AssertionError("Unsupported capability grant must fail closed");
            } catch (IOException expected) {
                // Expected.
            }
        } finally {
            deleteTree(directory);
        }
    }

    private static void tamperedAuthenticationTagFailsClosed() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-tampered-");
        try {
            FilePluginGrantStore store = new FilePluginGrantStore(
                    directory.toFile(), REGISTRY, TEST_INTEGRITY);
            PluginSession session = session();
            store.save(grant(session));
            Path file = directory.resolve("plugin-grants.json");
            String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            String marker = "\"mac\":\"";
            int macStart = json.indexOf(marker) + marker.length();
            if (macStart < marker.length() || macStart >= json.length()) {
                throw new AssertionError("MAC field was not written");
            }
            char original = json.charAt(macStart);
            char changed = original == 'A' ? 'B' : 'A';
            json = json.substring(0, macStart) + changed + json.substring(macStart + 1);
            Files.write(file, json.getBytes(StandardCharsets.UTF_8));
            assertions++;
            try {
                store.find(session.getPluginId(), session.getPluginVersion(),
                        "browser.navigation.read", 1);
                throw new AssertionError("Tampered MAC must fail closed");
            } catch (IOException expected) {
                // Expected.
            }
        } finally {
            deleteTree(directory);
        }
    }

    private static void changedAuthenticationKeyFailsClosed() throws Exception {
        Path directory = Files.createTempDirectory("extenza-grants-wrong-key-");
        try {
            FilePluginGrantStore writer = new FilePluginGrantStore(
                    directory.toFile(), REGISTRY, TEST_INTEGRITY);
            PluginSession session = session();
            writer.save(grant(session));
            FilePluginGrantStore reader = new FilePluginGrantStore(
                    directory.toFile(), REGISTRY, WRONG_TEST_INTEGRITY);
            assertions++;
            try {
                reader.find(session.getPluginId(), session.getPluginVersion(),
                        "browser.navigation.read", 1);
                throw new AssertionError("Changed authentication key must fail closed");
            } catch (IOException expected) {
                // Expected.
            }
        } finally {
            deleteTree(directory);
        }
    }

    private static void writeEnvelope(Path file, String payload,
                                      PluginGrantIntegrity integrity) throws Exception {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        byte[] mac = integrity.sign(bytes);
        String envelope = "{\"schemaVersion\":2,\"payload\":\""
                + java.util.Base64.getEncoder().encodeToString(bytes)
                + "\",\"mac\":\""
                + java.util.Base64.getEncoder().encodeToString(mac) + "\"}";
        Files.write(file, envelope.getBytes(StandardCharsets.UTF_8));
    }

    private static final class TestIntegrity implements PluginGrantIntegrity {
        private final byte[] key;

        TestIntegrity(String key) {
            this.key = key.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public byte[] sign(byte[] payload) throws IOException {
            try {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(key, "HmacSHA256"));
                return mac.doFinal(payload);
            } catch (GeneralSecurityException exception) {
                throw new IOException("Test HMAC failed", exception);
            }
        }

        @Override
        public boolean verify(byte[] payload, byte[] authenticationTag) throws IOException {
            return MessageDigest.isEqual(sign(payload), authenticationTag);
        }
    }

    private static PluginSession session() {
        return new PluginSession(PACKAGE, true, true);
    }

    private static PluginGrant grant(PluginSession session) {
        return new PluginGrant(session.getPluginId(), session.getPluginVersion(),
                "browser.navigation.read", 1,
                PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                PluginGrant.Decision.GRANTED, NOW - 1000, 0,
                PluginPermissionBroker.CURRENT_GRANT_POLICY_VERSION);
    }

    private static void equal(Object expected, Object actual, String message) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected <" + expected
                    + "> but was <" + actual + ">");
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (java.util.stream.Stream<Path> paths = Files.walk(root)) {
            paths.sorted((left, right) -> right.compareTo(left)).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException exception) {
                    throw new RuntimeException(exception);
                }
            });
        } catch (RuntimeException exception) {
            if (exception.getCause() instanceof IOException) {
                throw (IOException) exception.getCause();
            }
            throw exception;
        }
    }
}
