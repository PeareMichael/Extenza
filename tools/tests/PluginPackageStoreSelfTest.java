package com.extenza.browser.plugins;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Dependency-free tests for atomic, disabled-by-default plugin installation. */
public final class PluginPackageStoreSelfTest {
    private static final byte[] MAIN =
            "export const plugin = true;".getBytes(StandardCharsets.UTF_8);
    private static int assertions;

    public static void main(String[] args) throws Exception {
        File temp = Files.createTempDirectory("extenza-package-store").toFile();
        try {
            File archive = new File(temp, "sample.extenza");
            writePackage(archive);
            File root = new File(temp, "private-plugins");
            PluginPublisherTrustStore noPublisherKeys = new PluginPublisherTrustStore() {
                @Override public TrustedPublisherKey find(String publisherId, String fingerprint) {
                    return null;
                }
                @Override public void enroll(String publisherId, byte[] key, String fingerprint,
                        long enrolledAt) { throw new UnsupportedOperationException(); }
                @Override public void rotate(String publisherId, String oldFingerprint, byte[] newKey,
                        String newFingerprint, byte[] authorization, long rotatedAt) {
                    throw new UnsupportedOperationException();
                }
                @Override public void revoke(String publisherId, String fingerprint, long revokedAt) {
                    throw new UnsupportedOperationException();
                }
            };
            PluginPackageValidator sharedValidator = new PluginPackageValidator();
            PluginPackageSignatureVerifier noTrustedPublishers =
                    new PluginPackageSignatureVerifier(noPublisherKeys);
            PluginPackageStore store = new PluginPackageStore(root, new PluginPackageValidator());

            PluginPackageStore.InstalledPlugin installed = store.install(archive);
            equal("com.example.reading-tools", installed.getId(), "plugin ID");
            equal("1.2.0", installed.getVersion(), "version");
            equal(false, installed.isEnabled(), "new plugin remains disabled");
            equal(false, installed.isPublisherVerified(), "publisher remains unverified");
            equal(true, new File(installed.getDirectory(), "plugin/main.js").isFile(),
                    "entry extracted");
            equal(true, new File(installed.getDirectory(), ".extenza-install-record").isFile(),
                    "host record written");

            PluginPackageRegistry registry = new PluginPackageRegistry(root,
                    sharedValidator, noTrustedPublishers);
            equal(1, registry.scan().getInstalled().size(), "registry recovers installed package");
            equal(0, registry.scan().getIssues().size(), "registry reports no recovery issues");
            PluginPackageRegistry.InstalledPackage recovered = registry.scan().getInstalled().get(0);
            equal(true, recovered.isUnsigned(), "registry identifies unsigned package");
            equal("com.example.reading-tools", recovered.getValidatedPackage().getPluginId(),
                    "registry restores validated unsigned manifest");
            PluginSession unsignedSession = new PluginSession(
                    recovered.getValidatedPackage(), true, true);
            equal(true, unsignedSession.isExecutionAdmissionValid(),
                    "recovered unsigned session is admitted without publisher trust");
            equal(true, unsignedSession.isActive(), "unsigned session requires explicit enabled state");
            equal(true, unsignedSession.matchesSignedEntry(new String(MAIN, StandardCharsets.UTF_8)),
                    "unsigned runtime entry is bound to validated SHA-256 inventory");
            equal(false, unsignedSession.isPublisherVerified(),
                    "unsigned runtime never claims publisher authenticity");
            registry.uninstall(installed.getId());
            equal(0, registry.scan().getInstalled().size(), "verified package uninstalls");
            installed = store.install(archive);
            File tamperedEntry = new File(installed.getDirectory(), "plugin/main.js");
            tamperedEntry.setWritable(true, true);
            Files.write(tamperedEntry.toPath(), "tampered".getBytes(StandardCharsets.UTF_8));
            equal(0, registry.scan().getInstalled().size(), "tampered package is not recovered");
            equal(1, registry.scan().getIssues().size(), "tampered package is reported");
            assertions++;
            try { registry.uninstall(installed.getId()); throw new AssertionError("Tampered package must not uninstall"); }
            catch (java.io.IOException expected) { }
            assertions++;
            try {
                store.install(archive);
                throw new AssertionError("Duplicate install should fail");
            } catch (java.io.IOException expected) {
                if (!expected.getMessage().contains("already installed")) throw expected;
            }

            PluginPackageValidator coordinatorValidator = new PluginPackageValidator();
            PluginPackageStore coordinatorStore = new PluginPackageStore(
                    new File(temp, "coordinator-plugins"), coordinatorValidator);
            PluginInstallationCoordinator coordinator = new PluginInstallationCoordinator(
                    coordinatorValidator, new PluginPackageSignatureVerifier(noPublisherKeys),
                    coordinatorStore);
            equal(PluginInstallationCoordinator.AdmissionStatus.UNSIGNED_REVIEW_REQUIRED,
                    coordinator.inspect(archive).getStatus(), "unsigned package requires explicit review");
            PluginPackageStore.InstalledPlugin admitted = coordinator.installUnsigned(archive);
            equal(false, admitted.isEnabled(), "coordinator unsigned install remains disabled");
            equal(false, admitted.isPublisherVerified(), "coordinator unsigned install has no publisher claim");

            File invalid = new File(temp, "invalid.extenza");
            Files.write(invalid.toPath(), "not a zip".getBytes(StandardCharsets.UTF_8));
            assertions++;
            try {
                store.install(invalid);
                throw new AssertionError("Invalid archive should fail");
            } catch (PluginPackageValidator.ValidationException expected) {
                equal(1, root.listFiles().length, "failed import leaves no registry entry");
            }
            System.out.println("PluginPackageStore: " + assertions + " assertions passed");
        } finally {
            delete(temp);
        }
    }

    private static void writePackage(File archive) throws Exception {
        String manifest = "{"
                + "\"manifestVersion\":1,"
                + "\"id\":\"com.example.reading-tools\","
                + "\"version\":\"1.2.0\","
                + "\"name\":\"Reading Tools\","
                + "\"description\":\"Optional reading utilities.\","
                + "\"publisher\":{\"id\":\"com.example\",\"displayName\":\"Example Publisher\"},"
                + "\"entry\":\"plugin/main.js\","
                + "\"runtime\":{\"name\":\"extenza-js\",\"apiVersion\":\"1\"},"
                + "\"apiCompatibility\":{\"minimum\":\"1.0.0\",\"maximumExclusive\":\"2.0.0\"},"
                + "\"requestedCapabilities\":[{\"id\":\"browser.navigation.read\",\"version\":1,"
                + "\"reason\":\"Read limited current navigation metadata.\"}],"
                + "\"dependencies\":[],"
                + "\"files\":[{\"path\":\"plugin/main.js\",\"size\":" + MAIN.length
                + ",\"sha256\":\"" + sha256(MAIN) + "\"}],"
                + "\"dataSchemaVersion\":1}";
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            put(zip, "manifest.json", manifest.getBytes(StandardCharsets.UTF_8));
            put(zip, "plugin/main.js", MAIN);
        }
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String sha256(byte[] bytes) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder value = new StringBuilder();
        for (byte b : hash) {
            value.append(Character.forDigit((b >>> 4) & 15, 16));
            value.append(Character.forDigit(b & 15, 16));
        }
        return value.toString();
    }

    private static void equal(Object expected, Object actual, String label) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private static void delete(File file) {
        if (file == null || !file.exists()) return;
        file.setWritable(true, true);
        File[] children = file.listFiles();
        if (children != null) for (File child : children) delete(child);
        file.delete();
    }
}
