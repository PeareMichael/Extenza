package com.extenza.browser.plugins;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Dependency-free hostile-package tests for PluginPackageValidator. */
public final class PluginPackageValidatorSelfTest {
    private static final PluginPackageValidator VALIDATOR = new PluginPackageValidator();
    private static final byte[] MAIN_JS =
            "globalThis.plugin = Object.freeze({activate: function() { return true; }});"
                    .getBytes(StandardCharsets.UTF_8);
    private static int assertions;

    public static void main(String[] args) throws Exception {
        acceptsAValidPackageButMarksPublisherUnverified();
        rejectsPathTraversal();
        rejectsDuplicateJsonKeys();
        rejectsFileHashMismatch();
        rejectsUnlistedArchiveFiles();
        rejectsInvalidPluginIdentity();
        rejectsUnknownManifestFields();
        rejectsUnknownCapabilities();
        rejectsUnsupportedCapabilityVersions();
        capabilityRegistryStartsWithLeastPrivilege();
        rejectsDirectoryEntries();
        rejectsMalformedZip();
        System.out.println("PluginPackageValidator: " + assertions + " assertions passed");
    }

    private static void acceptsAValidPackageButMarksPublisherUnverified() throws Exception {
        PluginPackageValidator.Result result = validate(zip(validManifest(), payload()));
        equal("com.example.reading-tools", result.getPluginId(), "plugin ID");
        equal("1.2.0", result.getVersion(), "plugin version");
        equal("Reading Tools", result.getName(), "plugin name");
        equal("plugin/main.js", result.getEntryPath(), "entry path");
        equal(1, result.getFileCount(), "file count");
        equal(1, result.getCapabilityCount(), "capability count");
        equal(false, result.isPublisherVerified(), "publisher is not verified");
        equal(true, result.requiresExplicitUserTrust(), "explicit trust required");
    }

    private static void rejectsPathTraversal() throws Exception {
        Map<String, byte[]> files = payload();
        files.put("../outside.js", MAIN_JS);
        rejects(zip(validManifest(), files), "INVALID_PATH");
    }

    private static void rejectsDuplicateJsonKeys() throws Exception {
        String manifest = validManifest().replace(
                "\"manifestVersion\":1,",
                "\"manifestVersion\":1,\"manifestVersion\":1,");
        rejects(zip(manifest, payload()), "INVALID_MANIFEST_JSON");
    }

    private static void rejectsFileHashMismatch() throws Exception {
        String manifest = validManifest().replace(sha256(MAIN_JS), repeat('0', 64));
        rejects(zip(manifest, payload()), "FILE_HASH_MISMATCH");
    }

    private static void rejectsUnlistedArchiveFiles() throws Exception {
        Map<String, byte[]> files = payload();
        files.put("plugin/extra.js", "extra".getBytes(StandardCharsets.UTF_8));
        rejects(zip(validManifest(), files), "FILE_INVENTORY_MISMATCH");
    }

    private static void rejectsInvalidPluginIdentity() throws Exception {
        String manifest = validManifest().replace(
                "com.example.reading-tools", "Bad.Plugin");
        rejects(zip(manifest, payload()), "INVALID_PLUGIN_ID");
    }

    private static void rejectsUnknownManifestFields() throws Exception {
        String manifest = validManifest().replace(
                "\"manifestVersion\":1,",
                "\"manifestVersion\":1,\"trusted\":true,");
        rejects(zip(manifest, payload()), "UNKNOWN_FIELD");
    }

    private static void rejectsUnknownCapabilities() throws Exception {
        String manifest = validManifest().replace(
                "browser.navigation.read", "browser.cookies.read");
        rejects(zip(manifest, payload()), "UNSUPPORTED_CAPABILITY");
    }

    private static void rejectsUnsupportedCapabilityVersions() throws Exception {
        String manifest = validManifest().replace(
                "\"version\":1,\"reason\":",
                "\"version\":2,\"reason\":");
        rejects(zip(manifest, payload()), "UNSUPPORTED_CAPABILITY");
    }

    private static void capabilityRegistryStartsWithLeastPrivilege() throws Exception {
        PluginCapabilityRegistry registry = new PluginCapabilityRegistry();
        equal(5, registry.size(), "initial capability count");
        equal(PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                registry.find("browser.navigation.read").getScope(),
                "navigation capability scope");
        equal(PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                registry.find("ui.toast.show").getScope(),
                "toast capability scope");
        equal(PluginCapabilityRegistry.Scope.CURRENT_SESSION,
                registry.find("ui.panel.show").getScope(),
                "native panel capability scope");
        equal(PluginCapabilityRegistry.Risk.MEDIUM,
                registry.find("ui.panel.show").getRisk(),
                "native panel capability risk");
        equal(null, registry.find("browser.ui.contribute"),
                "arbitrary plugin UI contribution remains unavailable");
        equal(PluginCapabilityRegistry.Scope.PLUGIN_NAMESPACE,
                registry.find("storage.plugin.write").getScope(),
                "storage capability scope");
        equal(null, registry.find("browser.cookies.read"), "cookies capability absent");
    }

    static PluginPackageValidator.Result validatedSample() throws Exception {
        return validate(zip(validManifest(), payload()));
    }

    private static void rejectsDirectoryEntries() throws Exception {
        byte[] archive = zipWithDirectoryEntry(validManifest(), payload());
        rejects(archive, "DIRECTORY_ENTRY");
    }

    private static void rejectsMalformedZip() throws Exception {
        rejects("not a zip".getBytes(StandardCharsets.UTF_8), "INVALID_ARCHIVE");
    }

    private static PluginPackageValidator.Result validate(byte[] archive) throws Exception {
        return VALIDATOR.validate(new ByteArrayInputStream(archive));
    }

    private static void rejects(byte[] archive, String expectedCode) throws Exception {
        assertions++;
        try {
            validate(archive);
            throw new AssertionError("Expected validation failure " + expectedCode);
        } catch (PluginPackageValidator.ValidationException exception) {
            if (!expectedCode.equals(exception.getCode())) {
                throw new AssertionError("Expected " + expectedCode + " but was "
                        + exception.getCode());
            }
        }
    }

    static Map<String, byte[]> payload() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("plugin/main.js", MAIN_JS);
        return files;
    }

    static String validManifest() throws Exception {
        return "{"
                + "\"manifestVersion\":1,"
                + "\"id\":\"com.example.reading-tools\","
                + "\"version\":\"1.2.0\","
                + "\"name\":\"Reading Tools\","
                + "\"description\":\"Optional reading utilities.\","
                + "\"publisher\":{\"id\":\"com.example\",\"displayName\":\"Example Publisher\"},"
                + "\"entry\":\"plugin/main.js\","
                + "\"runtime\":{\"name\":\"extenza-js\",\"apiVersion\":\"1\"},"
                + "\"apiCompatibility\":{\"minimum\":\"1.0.0\",\"maximumExclusive\":\"2.0.0\"},"
                + "\"requestedCapabilities\":[{"
                + "\"id\":\"browser.navigation.read\",\"version\":1,"
                + "\"reason\":\"Read limited current navigation metadata.\"}],"
                + "\"dependencies\":[],"
                + "\"files\":[{\"path\":\"plugin/main.js\",\"size\":" + MAIN_JS.length
                + ",\"sha256\":\"" + sha256(MAIN_JS) + "\"}],"
                + "\"dataSchemaVersion\":1"
                + "}";
    }

    static byte[] zip(String manifest, Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            put(zip, "manifest.json", manifest.getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                put(zip, file.getKey(), file.getValue());
            }
        }
        return output.toByteArray();
    }

    private static byte[] zipWithDirectoryEntry(String manifest, Map<String, byte[]> files)
            throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            put(zip, "plugin/", new byte[0]);
            put(zip, "manifest.json", manifest.getBytes(StandardCharsets.UTF_8));
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                put(zip, file.getKey(), file.getValue());
            }
        }
        return output.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String sha256(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder result = new StringBuilder();
        for (byte value : digest) {
            result.append(Character.forDigit((value >>> 4) & 0xf, 16));
            result.append(Character.forDigit(value & 0xf, 16));
        }
        return result.toString();
    }

    private static String repeat(char value, int count) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
    }

    private static void equal(Object expected, Object actual, String message) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected <" + expected
                    + "> but was <" + actual + ">");
        }
    }
}
