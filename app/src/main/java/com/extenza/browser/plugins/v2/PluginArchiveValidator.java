package com.extenza.browser.plugins.v2;

import com.extenza.browser.plugins.StrictJsonParser;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.HashSet;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Extracts and validates the structure/integrity of an EXTENZA .extplugin
 * archive. It does NOT authenticate the publisher signature and therefore
 * never marks the package trusted or installable.
 */
public final class PluginArchiveValidator {
    private static final int MAX_ENTRIES = 256;
    private static final long MAX_EXPANDED_BYTES = 20L * 1024L * 1024L;
    private static final long MAX_FILE_BYTES = 5L * 1024L * 1024L;
    private static final int MAX_MANIFEST_BYTES = 64 * 1024;
    private static final int MAX_INTEGRITY_BYTES = 128 * 1024;
    private static final int MAX_SIGNATURE_BYTES = 128;

    private final PluginManifestValidator manifestValidator;

    public PluginArchiveValidator() {
        this(new PluginManifestValidator());
    }

    PluginArchiveValidator(PluginManifestValidator manifestValidator) {
        if (manifestValidator == null) throw new IllegalArgumentException("Manifest validator required.");
        this.manifestValidator = manifestValidator;
    }

    public ValidatedArchive validateAndExtract(File archive, File privateStagingDirectory,
            int currentExtenzaApi, int androidSdk) throws IOException {
        if (archive == null || !archive.isFile() || archive.length() < 1
                || archive.length() > PluginDownloadService.MAX_PACKAGE_BYTES) {
            throw new IOException("Plugin archive is missing or exceeds the 50 MiB limit.");
        }
        if (privateStagingDirectory == null) throw new IOException("Private staging directory required.");
        if (!privateStagingDirectory.exists() && !privateStagingDirectory.mkdirs()) {
            throw new IOException("Could not create plugin staging directory.");
        }
        File stagingRoot = privateStagingDirectory.getCanonicalFile();
        if (!stagingRoot.isDirectory() || !stagingRoot.canWrite()) {
            throw new IOException("Plugin staging directory is not writable.");
        }
        File extraction = new File(stagingRoot, "extract-" + UUID.randomUUID());
        if (!extraction.mkdir()) throw new IOException("Could not create isolated extraction directory.");
        boolean success = false;
        try {
            TreeMap<String, byte[]> extractedHashes = new TreeMap<>();
            Set<String> seen = new HashSet<>();
            long totalExpanded = 0;
            int entryCount = 0;
            try (ZipFile zip = new ZipFile(archive)) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (++entryCount > MAX_ENTRIES) throw new IOException("Plugin archive has too many entries.");
                    String name = entry.getName();
                    validateEntryName(name);
                    if (!seen.add(name.toLowerCase(Locale.ROOT))) {
                        throw new IOException("Plugin archive contains duplicate or case-colliding paths.");
                    }
                    if (entry.isDirectory()) {
                        File directory = safeTarget(extraction, name);
                        if (!directory.exists() && !directory.mkdirs()) {
                            throw new IOException("Could not create plugin asset directory.");
                        }
                        continue;
                    }
                    if (!isAllowedFile(name)) throw new IOException("Unsupported file in plugin archive: " + name);
                    File target = safeTarget(extraction, name);
                    File parent = target.getParentFile();
                    if (!parent.exists() && !parent.mkdirs()) {
                        throw new IOException("Could not create plugin package directory.");
                    }
                    if (!target.createNewFile()) throw new IOException("Duplicate or unsafe plugin file.");
                    MessageDigest digest = sha256();
                    long fileBytes = 0;
                    try (InputStream input = zip.getInputStream(entry);
                         FileOutputStream output = new FileOutputStream(target, false)) {
                        byte[] buffer = new byte[8192];
                        int count;
                        while ((count = input.read(buffer)) != -1) {
                            fileBytes += count;
                            totalExpanded += count;
                            if (fileBytes > MAX_FILE_BYTES || totalExpanded > MAX_EXPANDED_BYTES) {
                                throw new IOException("Plugin archive expands beyond allowed limits.");
                            }
                            output.write(buffer, 0, count);
                            digest.update(buffer, 0, count);
                        }
                        output.getFD().sync();
                    }
                    extractedHashes.put(name, digest.digest());
                }
            }

            requireFile(extractedHashes, "plugin.json");
            requireFile(extractedHashes, "runtime/main.js");
            requireFile(extractedHashes, "integrity.json");
            requireFile(extractedHashes, "signature.ed25519");
            byte[] manifestBytes = readBounded(new File(extraction, "plugin.json"), MAX_MANIFEST_BYTES);
            byte[] integrityBytes = readBounded(new File(extraction, "integrity.json"), MAX_INTEGRITY_BYTES);
            byte[] signature = readBounded(new File(extraction, "signature.ed25519"), MAX_SIGNATURE_BYTES);
            if (signature.length != 64) throw new IOException("Ed25519 signature must be exactly 64 bytes.");

            PluginManifestValidator.Manifest manifest;
            try {
                manifest = manifestValidator.validate(decodeUtf8(manifestBytes),
                        currentExtenzaApi, androidSdk);
            } catch (PluginManifestValidator.IOExceptionLike exception) {
                throw new IOException("Plugin manifest validation failed: " + exception.getMessage(), exception);
            }
            verifyIntegrity(integrityBytes, extractedHashes);

            byte[] signaturePayload = createSignaturePayload(manifestBytes, extractedHashes);
            success = true;
            return new ValidatedArchive(extraction, manifest, signature, signaturePayload,
                    totalExpanded, extractedHashes.size());
        } catch (JSONException exception) {
            throw new IOException("Plugin integrity manifest is malformed.", exception);
        } finally {
            if (!success) deleteRecursively(extraction);
        }
    }

    private static void validateEntryName(String name) throws IOException {
        if (name == null || name.isEmpty() || name.length() > 240
                || name.startsWith("/") || name.startsWith("\\")
                || name.indexOf('\\\\') >= 0 || name.indexOf(':') >= 0
                || name.indexOf(0) >= 0 || !name.matches("[A-Za-z0-9._/-]+")) {
            throw new IOException("Plugin archive contains an unsafe path.");
        }
        String[] segments = name.split("/", -1);
        if (segments.length > 8) throw new IOException("Plugin archive path is too deep.");
        for (int index = 0; index < segments.length; index++) {
            String segment = segments[index];
            if (segment.isEmpty()) {
                if (index == segments.length - 1 && name.endsWith("/")) continue;
                throw new IOException("Plugin archive contains an empty path segment.");
            }
            if (".".equals(segment) || "..".equals(segment)) {
                throw new IOException("Plugin archive contains path traversal.");
            }
        }
    }

    private static boolean isAllowedFile(String name) {
        return "plugin.json".equals(name)
                || "runtime/main.js".equals(name)
                || "integrity.json".equals(name)
                || "signature.ed25519".equals(name)
                || name.startsWith("assets/") && name.length() > "assets/".length();
    }

    private static File safeTarget(File root, String relative) throws IOException {
        File target = new File(root, relative).getCanonicalFile();
        if (!target.toPath().startsWith(root.getCanonicalFile().toPath())) {
            throw new IOException("Plugin archive path escaped extraction directory.");
        }
        return target;
    }

    private static void requireFile(TreeMap<String, byte[]> files, String name) throws IOException {
        if (!files.containsKey(name)) throw new IOException("Plugin archive is missing " + name + ".");
    }

    private static void verifyIntegrity(byte[] integrityBytes,
            TreeMap<String, byte[]> extractedHashes) throws IOException, JSONException {
        String integrityJson = decodeUtf8(integrityBytes);
        try {
            StrictJsonParser.parse(integrityJson);
        } catch (StrictJsonParser.ParseException exception) {
            throw new IOException("Plugin integrity JSON is invalid or ambiguous.", exception);
        }
        JSONObject root = new JSONObject(integrityJson);
        if (root.length() != 2 || root.getInt("formatVersion") != 1) {
            throw new IOException("Unsupported or ambiguous integrity format.");
        }
        JSONObject declared = root.getJSONObject("files");
        Set<String> actualNames = new HashSet<>(extractedHashes.keySet());
        actualNames.remove("integrity.json");
        actualNames.remove("signature.ed25519");
        if (declared.length() != actualNames.size()) {
            throw new IOException("Plugin integrity file list does not match archive contents.");
        }
        for (String name : actualNames) {
            String expected = declared.optString(name, "");
            if (!expected.matches("(?i)[0-9a-f]{64}")) {
                throw new IOException("Missing or invalid digest for " + name + ".");
            }
            String actual = toHex(extractedHashes.get(name));
            if (!actual.equalsIgnoreCase(expected)) {
                throw new IOException("Plugin file integrity check failed: " + name);
            }
        }
    }

    private static byte[] createSignaturePayload(byte[] manifestBytes,
            TreeMap<String, byte[]> extractedHashes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write("EXTENZA-PLUGIN-SIGNATURE-V1\n".getBytes(StandardCharsets.UTF_8));
        output.write(manifestBytes);
        output.write('\n');
        for (String name : extractedHashes.keySet()) {
            if ("integrity.json".equals(name) || "signature.ed25519".equals(name)) continue;
            output.write(name.getBytes(StandardCharsets.UTF_8));
            output.write(':');
            output.write(toHex(extractedHashes.get(name)).getBytes(StandardCharsets.US_ASCII));
            output.write('\n');
        }
        return output.toByteArray();
    }

    private static String decodeUtf8(byte[] bytes) throws IOException {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException exception) {
            throw new IOException("Plugin metadata is not valid UTF-8.", exception);
        }
    }

    private static byte[] readBounded(File file, int max) throws IOException {
        long length = file.length();
        if (length < 1 || length > max) throw new IOException("Plugin metadata file has invalid size.");
        return Files.readAllBytes(file.toPath());
    }

    private static MessageDigest sha256() throws IOException {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 is unavailable.", exception);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        file.delete();
    }

    public static final class ValidatedArchive {
        private final File directory;
        private final PluginManifestValidator.Manifest manifest;
        private final byte[] signature;
        private final byte[] signaturePayload;
        private final long expandedBytes;
        private final int fileCount;

        private ValidatedArchive(File directory, PluginManifestValidator.Manifest manifest,
                byte[] signature, byte[] signaturePayload, long expandedBytes, int fileCount) {
            this.directory = directory; this.manifest = manifest;
            this.signature = signature.clone(); this.signaturePayload = signaturePayload.clone();
            this.expandedBytes = expandedBytes; this.fileCount = fileCount;
        }
        public File getDirectory() { return directory; }
        public PluginManifestValidator.Manifest getManifest() { return manifest; }
        public byte[] getSignature() { return signature.clone(); }
        public byte[] getSignaturePayload() { return signaturePayload.clone(); }
        public long getExpandedBytes() { return expandedBytes; }
        public int getFileCount() { return fileCount; }
        public boolean isPublisherVerified() { return false; }
        public boolean isInstallable() { return false; }
        public void discard() { deleteRecursively(directory); }
    }
}
