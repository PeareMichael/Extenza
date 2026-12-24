package com.extenza.browser.plugins;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Dependency-free tests for the in-app plugin package builder and signing contract. */
public final class PluginPackageBuilderSelfTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        buildsUnsignedPersonalUsePackage();
        rejectsUnknownAndDuplicateCapabilities();
        rejectsOversizedSource();
        System.out.println("PluginPackageBuilder: " + assertions + " assertions passed");
    }

    private static void buildsUnsignedPersonalUsePackage() throws Exception {
        Path directory = Files.createTempDirectory("extenza-plugin-builder-");
        try {
            KeyPair pair = keyPair();
            MemoryTrustStore trust = new MemoryTrustStore();
            PluginPackageValidator validator = new PluginPackageValidator();
            PluginPackageSignatureVerifier verifier = new PluginPackageSignatureVerifier(trust);
            PluginPackageBuilder builder = new PluginPackageBuilder(validator,
                    new PluginCapabilityRegistry(), new TestSigner(pair), trust, verifier);
            List<PluginPackageBuilder.CapabilitySpec> capabilities = new ArrayList<>();
            capabilities.add(new PluginPackageBuilder.CapabilitySpec(
                    "browser.navigation.read", 1, "Read the current page origin."));
            capabilities.add(new PluginPackageBuilder.CapabilitySpec(
                    "ui.toast.show", 1, "Show a brief status message."));
            String source = "(async () => { const page = await extenza.request("
                    + "'browser.navigation.read', 1, {}); await extenza.request("
                    + "'ui.toast.show', 1, {message: 'Hello from EXTENZA'}); })();";
            PluginPackageBuilder.BuildResult built = builder.build("com.example.hello",
                    "Hello Plugin", "1.0.0", "A personal-use test plugin.", source,
                    capabilities, directory.toFile());
            File archive = built.getArchive();
            equal(true, archive.isFile() && archive.length() > 0, "builder creates archive");
            equal("com.example.hello", built.getValidatedPackage().getPluginId(),
                    "validated plugin ID");
            equal(PluginPackageSignatureVerifier.Status.PERSONAL_USE_UNSIGNED,
                    verifier.verify(built.getValidatedPackage()).getStatus(),
                    "builder creates an unsigned package for personal use");
            equal(true, verifier.verify(built.getValidatedPackage()).isAcceptedForPersonalUse(),
                    "unsigned package is accepted only by personal-use policy");
            equal(false, built.getValidatedPackage().hasSignature(),
                    "builder does not add publisher signature");
            equal(built.getPublisherFingerprint(),
                    built.getValidatedPackage().getPublisherKeyFingerprint(),
                    "builder result fingerprint matches manifest");
            equal(null, trust.find(PluginPackageBuilder.LOCAL_PUBLISHER_ID,
                    built.getPublisherFingerprint()), "builder does not create or enroll a signing key");

            Map<String, String> entries = readZip(archive);
            equal(true, entries.containsKey("manifest.json"), "manifest is packaged");
            equal(source, entries.get("plugin/main.js"), "exact source is packaged");
            equal(false, entries.get("manifest.json").contains("\"signature\""),
                    "manifest contains no signature block");
            archive.delete();
        } finally { deleteTree(directory); }
    }

    private static void rejectsUnknownAndDuplicateCapabilities() throws Exception {
        Path directory = Files.createTempDirectory("extenza-plugin-builder-invalid-");
        try {
            KeyPair pair = keyPair();
            MemoryTrustStore trust = new MemoryTrustStore();
            PluginPackageBuilder builder = new PluginPackageBuilder(
                    new PluginPackageValidator(), new PluginCapabilityRegistry(),
                    new TestSigner(pair), trust, new PluginPackageSignatureVerifier(trust));
            List<PluginPackageBuilder.CapabilitySpec> unknown = new ArrayList<>();
            unknown.add(new PluginPackageBuilder.CapabilitySpec(
                    "device.camera.capture", 1, "This capability is not available."));
            expectIo(() -> builder.build("com.example.bad", "Bad", "1.0.0", "Bad plugin",
                    "void 0;", unknown, directory.toFile()), "unknown capability rejected");

            List<PluginPackageBuilder.CapabilitySpec> duplicate = new ArrayList<>();
            duplicate.add(new PluginPackageBuilder.CapabilitySpec(
                    "storage.plugin.read", 1, "Read settings."));
            duplicate.add(new PluginPackageBuilder.CapabilitySpec(
                    "storage.plugin.read", 1, "Read settings again."));
            expectIo(() -> builder.build("com.example.duplicate", "Duplicate", "1.0.0",
                    "Duplicate capability", "void 0;", duplicate, directory.toFile()),
                    "duplicate capability rejected");
        } finally { deleteTree(directory); }
    }

    private static void rejectsOversizedSource() throws Exception {
        Path directory = Files.createTempDirectory("extenza-plugin-builder-size-");
        try {
            KeyPair pair = keyPair();
            MemoryTrustStore trust = new MemoryTrustStore();
            PluginPackageBuilder builder = new PluginPackageBuilder(
                    new PluginPackageValidator(), new PluginCapabilityRegistry(),
                    new TestSigner(pair), trust, new PluginPackageSignatureVerifier(trust));
            String oversized = repeat('x', 512 * 1024 + 1);
            expectIo(() -> builder.build("com.example.large", "Large", "1.0.0",
                    "Oversized source", oversized, new ArrayList<>(), directory.toFile()),
                    "oversized source rejected");
        } finally { deleteTree(directory); }
    }

    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    private static Map<String, String> readZip(File archive) throws IOException {
        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = zip.read(buffer)) != -1) bytes.write(buffer, 0, read);
                entries.put(entry.getName(), new String(bytes.toByteArray(), StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return entries;
    }

    private static void expectIo(IoAction action, String label) throws Exception {
        assertions++;
        try { action.run(); throw new AssertionError(label + " must fail"); }
        catch (IOException expected) { }
        catch (PluginPackageValidator.ValidationException expected) { }
    }

    private static void equal(Object expected, Object actual, String label) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private static String repeat(char value, int count) {
        StringBuilder out = new StringBuilder(count);
        for (int index = 0; index < count; index++) out.append(value);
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

    private static final class TestSigner implements PluginPublisherSigner {
        private final KeyPair pair;
        TestSigner(KeyPair pair) { this.pair = pair; }
        @Override public byte[] getPublicKeyEncoded() {
            return pair.getPublic().getEncoded().clone();
        }
        @Override public byte[] sign(byte[] payload) throws IOException {
            try {
                Signature signer = Signature.getInstance("SHA256withECDSA");
                signer.initSign(pair.getPrivate());
                signer.update(payload);
                return signer.sign();
            } catch (java.security.GeneralSecurityException exception) {
                throw new IOException("Test signing failed", exception);
            }
        }
    }

    private static final class MemoryTrustStore implements PluginPublisherTrustStore {
        private final Map<String, TrustedPublisherKey> records = new HashMap<>();
        private String key(String publisher, String fingerprint) {
            return publisher + "|" + fingerprint;
        }
        @Override public TrustedPublisherKey find(String publisher, String fingerprint) {
            return records.get(key(publisher, fingerprint));
        }
        @Override public void enroll(String publisher, byte[] publicKey, String confirmed,
                                     long enrolledAt) throws IOException {
            String actual = PluginPackageSignatureVerifier.fingerprint(publicKey);
            if (!actual.equals(confirmed) || records.containsKey(key(publisher, actual))) {
                throw new IOException("Publisher enrollment rejected");
            }
            records.put(key(publisher, actual), new TrustedPublisherKey(publisher, actual,
                    publicKey, TrustedPublisherKey.State.ACTIVE));
        }
        @Override public void rotate(String publisher, String oldFingerprint, byte[] newKey,
                String confirmed, byte[] authorization, long at) throws IOException {
            throw new IOException("Rotation not used by builder self-test");
        }
        @Override public void revoke(String publisher, String fingerprint, long at)
                throws IOException {
            TrustedPublisherKey existing = find(publisher, fingerprint);
            if (existing == null) throw new IOException("Unknown test publisher");
            records.put(key(publisher, fingerprint), new TrustedPublisherKey(publisher,
                    fingerprint, existing.getX509PublicKey(), TrustedPublisherKey.State.REVOKED));
        }
    }
}
