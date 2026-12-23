package com.extenza.browser.plugins;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Dependency-free tests for plugin namespace isolation and capability dispatch. */
public final class PluginNamespaceStoreSelfTest {
    private static int assertions;
    private static final PluginGrantIntegrity INTEGRITY = new TestIntegrity("test namespace key");
    private static final PluginGrantIntegrity WRONG = new TestIntegrity("wrong namespace key");

    public static void main(String[] args) throws Exception {
        persistsAndSeparatesPluginNamespaces();
        rejectsInvalidKeysAndOversizedValues();
        detectsTamperingAndWrongKeystoreKey();
        uninstallClearsPluginNamespace();
        dispatchesOnlyAllowlistedCapabilityPayloads();
        limitsNavigationDataToOrigin();
        System.out.println("PluginNamespaceStore: " + assertions + " assertions passed");
    }

    private static void persistsAndSeparatesPluginNamespaces() throws Exception {
        Path root = Files.createTempDirectory("extenza-ns-");
        try {
            PluginNamespaceStore first = new PluginNamespaceStore(root.toFile(), INTEGRITY);
            first.put("com.example.alpha", "theme", "dark");
            first.put("com.example.beta", "theme", "light");
            PluginNamespaceStore second = new PluginNamespaceStore(root.toFile(), INTEGRITY);
            equal("dark", second.get("com.example.alpha", "theme"), "alpha value persisted");
            equal("light", second.get("com.example.beta", "theme"), "beta value isolated");
            equal(null, second.get("com.example.alpha", "missing"), "missing key is null");
            second.remove("com.example.alpha", "theme");
            equal(null, first.get("com.example.alpha", "theme"), "remove visible to other instances");
        } finally { deleteTree(root); }
    }

    private static void rejectsInvalidKeysAndOversizedValues() throws Exception {
        Path root = Files.createTempDirectory("extenza-ns-bounds-");
        try {
            PluginNamespaceStore store = new PluginNamespaceStore(root.toFile(), INTEGRITY);
            expectFailure(() -> store.put("com.example.alpha", "../escape", "x"), "path-like key rejected");
            expectFailure(() -> store.put("com.example.alpha", "valid", repeat('x', 8193)),
                    "oversized value rejected");
            expectFailure(() -> store.put("bad/id", "valid", "x"), "invalid plugin ID rejected");
        } finally { deleteTree(root); }
    }

    private static void detectsTamperingAndWrongKeystoreKey() throws Exception {
        Path root = Files.createTempDirectory("extenza-ns-tamper-");
        try {
            PluginNamespaceStore store = new PluginNamespaceStore(root.toFile(), INTEGRITY);
            store.put("com.example.alpha", "token", "secret");
            File file = new File(root.toFile(), "com.example.alpha.bin");
            byte[] bytes = Files.readAllBytes(file.toPath());
            bytes[bytes.length - 1] ^= 1;
            Files.write(file.toPath(), bytes);
            expectFailure(() -> store.get("com.example.alpha", "token"), "tampered tag rejected");
            PluginNamespaceStore wrongKey = new PluginNamespaceStore(root.toFile(), WRONG);
            expectFailure(() -> wrongKey.get("com.example.alpha", "token"), "wrong integrity key rejected");
        } finally { deleteTree(root); }
    }

    private static void uninstallClearsPluginNamespace() throws Exception {
        Path root = Files.createTempDirectory("extenza-ns-uninstall-");
        try {
            PluginNamespaceStore store = new PluginNamespaceStore(root.toFile(), INTEGRITY);
            store.put("com.example.alpha", "remembered", "private-data");
            store.put("com.example.beta", "remembered", "keep-data");
            store.clearPlugin("com.example.alpha");
            equal(null, store.get("com.example.alpha", "remembered"),
                    "uninstall clears plugin namespace");
            equal("keep-data", store.get("com.example.beta", "remembered"),
                    "uninstall preserves other plugin namespace");
        } finally { deleteTree(root); }
    }

    private static void dispatchesOnlyAllowlistedCapabilityPayloads() throws Exception {
        Path root = Files.createTempDirectory("extenza-ns-dispatch-");
        try {
            PluginNamespaceStore store = new PluginNamespaceStore(root.toFile(), INTEGRITY);
            PluginCapabilityDispatcher dispatcher = new PluginCapabilityDispatcher(
                    store, () -> "https://example.com/path?token=secret#fragment");
            Capture capture = new Capture();
            PluginSession session = trustedSession();
            dispatcher.handle(session, "storage.plugin.write",
                    map("key", "colour", "value", "blue"), capture);
            equal(Boolean.TRUE, capture.result.get("saved"), "write capability saves value");
            capture = new Capture();
            dispatcher.handle(session, "storage.plugin.read",
                    map("key", "colour"), capture);
            equal("blue", capture.result.get("value"), "read capability returns own namespace");
            capture = new Capture();
            dispatcher.handle(session, "browser.cookies.read", new HashMap<>(), capture);
            equal("invalid-session", capture.error, "undeclared capability is rejected");
            capture = new Capture();
            dispatcher.handle(session, "storage.plugin.write",
                    map("key", "colour", "value", "blue", "pluginId", "com.attacker.other"),
                    capture);
            equal("operation-failed", capture.error, "extra identity field rejected");
            capture = new Capture();
            dispatcher.handle(session, "browser.navigation.read",
                    new HashMap<>(), capture);
            equal("https://example.com", capture.result.get("origin"),
                    "navigation capability returns origin only");
            equal(Boolean.TRUE, capture.result.get("secure"), "navigation security flag");
            equal(false, capture.result.toString().contains("secret"), "query string never exposed");
        } finally { deleteTree(root); }
    }

    private static void limitsNavigationDataToOrigin() throws Exception {
        Path root = Files.createTempDirectory("extenza-ns-navigation-");
        try {
            PluginCapabilityDispatcher dispatcher = new PluginCapabilityDispatcher(
                    new PluginNamespaceStore(root.toFile(), INTEGRITY),
                    () -> "file:///private/data");
            Capture capture = new Capture();
            PluginSession session = trustedSession();
            dispatcher.handle(session, "browser.navigation.read", new HashMap<>(), capture);
            equal(Boolean.FALSE, capture.result.get("available"), "non-web URL is not disclosed");
        } finally { deleteTree(root); }
    }

    private static PluginSession trustedSession() throws Exception {
        java.security.KeyPairGenerator generator = java.security.KeyPairGenerator.getInstance("EC");
        generator.initialize(new java.security.spec.ECGenParameterSpec("secp256r1"));
        java.security.KeyPair pair = generator.generateKeyPair();
        String fingerprint = PluginPackageSignatureVerifier.fingerprint(pair.getPublic().getEncoded());
        String manifest = PluginPackageValidatorSelfTest.validManifest().replace(
                "\"requestedCapabilities\":[{\"id\":\"browser.navigation.read\",\"version\":1,"
                        + "\"reason\":\"Read limited current navigation metadata.\"}]",
                "\"requestedCapabilities\":["
                        + "{\"id\":\"browser.navigation.read\",\"version\":1,\"reason\":\"Read navigation origin.\"},"
                        + "{\"id\":\"storage.plugin.read\",\"version\":1,\"reason\":\"Read private plugin settings.\"},"
                        + "{\"id\":\"storage.plugin.write\",\"version\":1,\"reason\":\"Save private plugin settings.\"}]");
        String unsigned = manifest.substring(0, manifest.length() - 1);
        String signatureField = ",\"signature\":{\"algorithm\":\"SHA256withECDSA\","
                + "\"keyFingerprint\":\"" + fingerprint + "\",\"publicKey\":\""
                + java.util.Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(pair.getPublic().getEncoded()) + "\",\"value\":\""
                + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[70])
                + "\"}}";
        PluginPackageValidator validator = new PluginPackageValidator();
        PluginPackageValidator.Result placeholder = validator.validate(
                new java.io.ByteArrayInputStream(PluginPackageValidatorSelfTest.zip(
                        unsigned + signatureField, PluginPackageValidatorSelfTest.payload())));
        java.security.Signature signer = java.security.Signature.getInstance("SHA256withECDSA");
        signer.initSign(pair.getPrivate());
        signer.update(placeholder.getSignaturePayload());
        String signedValue = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(signer.sign());
        String signedManifest = unsigned + ",\"signature\":{\"algorithm\":\"SHA256withECDSA\","
                + "\"keyFingerprint\":\"" + fingerprint + "\",\"publicKey\":\""
                + java.util.Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(pair.getPublic().getEncoded()) + "\",\"value\":\""
                + signedValue + "\"}}";
        PluginPackageValidator.Result validated = validator.validate(
                new java.io.ByteArrayInputStream(PluginPackageValidatorSelfTest.zip(
                        signedManifest, PluginPackageValidatorSelfTest.payload())));
        TestTrustStore trust = new TestTrustStore();
        trust.enroll(validated.getPublisherId(), pair.getPublic().getEncoded(), fingerprint, 1);
        return new PluginSession(validated, new PluginPackageSignatureVerifier(trust), true);
    }

    private static Map<String,Object> map(String... values) {
        Map<String,Object> result = new HashMap<>();
        for (int i=0;i<values.length;i+=2) result.put(values[i], values[i+1]);
        return result;
    }
    private static String repeat(char c, int count) {
        StringBuilder value = new StringBuilder(count);
        for (int i=0;i<count;i++) value.append(c);
        return value.toString();
    }
    private static void expectFailure(Throwing action, String message) throws Exception {
        try { action.run(); throw new AssertionError(message); }
        catch (IOException expected) { assertions++; }
    }
    private static void equal(Object expected, Object actual, String message) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected " + expected + " but got " + actual);
        }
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
    private static final class Capture implements PluginCapabilityDispatcher.ResultCallback {
        Map<String,Object> result;
        String error;
        public void onResult(Map<String,Object> value) { result=value; }
        public void onError(String code) { error=code; }
    }
    private static final class TestTrustStore implements PluginPublisherTrustStore {
        private final Map<String,TrustedPublisherKey> keys = new HashMap<>();
        public TrustedPublisherKey find(String publisher, String fingerprint) {
            return keys.get(publisher + "|" + fingerprint);
        }
        public void enroll(String publisher, byte[] key, String confirmed, long at)
                throws IOException {
            String actual = PluginPackageSignatureVerifier.fingerprint(key);
            if (!actual.equals(confirmed)) throw new IOException("Fingerprint mismatch");
            keys.put(publisher + "|" + actual, new TrustedPublisherKey(
                    publisher, actual, key, TrustedPublisherKey.State.ACTIVE));
        }
        public void revoke(String publisher, String fingerprint, long at) throws IOException {
            TrustedPublisherKey old = find(publisher, fingerprint);
            if (old == null) throw new IOException("Unknown publisher key");
            keys.put(publisher + "|" + fingerprint, new TrustedPublisherKey(
                    publisher, fingerprint, old.getX509PublicKey(),
                    TrustedPublisherKey.State.REVOKED));
        }
        public void rotate(String publisher, String oldFingerprint, byte[] newKey,
                String confirmed, byte[] authorization, long at) throws IOException {
            throw new IOException("Rotation not used in this test");
        }
    }

    private static final class TestIntegrity implements PluginGrantIntegrity {
        private final byte[] key;
        TestIntegrity(String value) { key=value.getBytes(java.nio.charset.StandardCharsets.UTF_8); }
        public byte[] sign(byte[] payload) throws IOException {
            try {
                Mac mac=Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(key,"HmacSHA256"));
                return mac.doFinal(payload);
            } catch (Exception exception) { throw new IOException(exception); }
        }
        public boolean verify(byte[] payload, byte[] tag) throws IOException {
            return MessageDigest.isEqual(sign(payload),tag);
        }
    }
}
