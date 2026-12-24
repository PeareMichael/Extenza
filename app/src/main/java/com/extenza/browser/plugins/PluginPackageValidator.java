package com.extenza.browser.plugins;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.PushbackInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Validates the structure and exact file hashes of an imported plugin archive.
 *
 * A successful result is not a trust or safety certification. Publisher
 * signatures and runtime isolation are separate gates; callers must keep
 * structurally valid packages disabled until explicit trust/permission review.
 */
public final class PluginPackageValidator {
    private final PluginCapabilityRegistry capabilityRegistry;

    public PluginPackageValidator() {
        this(new PluginCapabilityRegistry());
    }

    public PluginPackageValidator(PluginCapabilityRegistry capabilityRegistry) {
        if (capabilityRegistry == null) {
            throw new IllegalArgumentException("capabilityRegistry is required");
        }
        this.capabilityRegistry = capabilityRegistry;
    }

    public static final long MAX_ARCHIVE_BYTES = 20L * 1024L * 1024L;
    public static final long MAX_TOTAL_EXPANDED_BYTES = 50L * 1024L * 1024L;
    public static final long MAX_FILE_BYTES = 10L * 1024L * 1024L;
    public static final int MAX_ENTRIES = 256;
    public static final int MAX_MANIFEST_BYTES = 64 * 1024;

    private static final String MANIFEST_PATH = "manifest.json";
    private static final Pattern PLUGIN_ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern CAPABILITY_ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9_-]*)+$");
    private static final Pattern SEMVER = Pattern.compile(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");
    private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");

    public Result validate(InputStream input) throws ValidationException {
        if (input == null) throw invalid("MISSING_INPUT", "Package input is missing");

        PushbackInputStream source = new PushbackInputStream(
                new BufferedInputStream(input), 4);
        byte[] signatureBytes = new byte[4];
        int signatureLength;
        try {
            signatureLength = source.read(signatureBytes);
            if (signatureLength != 4) {
                throw invalid("INVALID_ARCHIVE", "Package is not a supported ZIP archive");
            }
            source.unread(signatureBytes, 0, signatureLength);
        } catch (IOException exception) {
            throw invalid("INVALID_ARCHIVE", "Package is not a supported ZIP archive");
        }
        int signature = (signatureBytes[0] & 0xff)
                | ((signatureBytes[1] & 0xff) << 8)
                | ((signatureBytes[2] & 0xff) << 16)
                | ((signatureBytes[3] & 0xff) << 24);
        if (signature != 0x04034b50 && signature != 0x06054b50) {
            throw invalid("INVALID_ARCHIVE", "Package is not a supported ZIP archive");
        }

        BoundedInputStream bounded = new BoundedInputStream(source, MAX_ARCHIVE_BYTES);
        Map<String, ArchiveFile> archiveFiles = new HashMap<>();
        Set<String> seenPaths = new HashSet<>();
        byte[] manifestBytes = null;
        long totalExpanded = 0;
        int entries = 0;

        try (ZipInputStream zip = new ZipInputStream(bounded, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) {
                    throw invalid("TOO_MANY_ENTRIES", "Package contains too many entries");
                }
                if (entry.isDirectory()) {
                    throw invalid("DIRECTORY_ENTRY", "Directory entries are not supported");
                }

                String path = validatePath(entry.getName());
                String collisionKey = path.toLowerCase(Locale.ROOT);
                if (!seenPaths.add(collisionKey)) {
                    throw invalid("DUPLICATE_PATH", "Package contains duplicate paths");
                }

                long declaredSize = entry.getSize();
                if (declaredSize > MAX_FILE_BYTES) {
                    throw invalid("FILE_TOO_LARGE", "Package file exceeds the size limit");
                }

                boolean isManifest = MANIFEST_PATH.equals(path);
                if (!isManifest && !path.startsWith("plugin/")) {
                    throw invalid("UNEXPECTED_PATH", "Package contains an unexpected root path");
                }

                MessageDigest digest = newSha256();
                ByteArrayOutputStream manifestOutput = isManifest
                        ? new ByteArrayOutputStream() : null;
                long fileSize = 0;
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    fileSize += read;
                    totalExpanded += read;
                    if (fileSize > (isManifest ? MAX_MANIFEST_BYTES : MAX_FILE_BYTES)) {
                        throw invalid("FILE_TOO_LARGE", "Package file exceeds the size limit");
                    }
                    if (totalExpanded > MAX_TOTAL_EXPANDED_BYTES) {
                        throw invalid("PACKAGE_TOO_LARGE", "Expanded package exceeds the size limit");
                    }
                    digest.update(buffer, 0, read);
                    if (manifestOutput != null) manifestOutput.write(buffer, 0, read);
                }
                zip.closeEntry();

                if (isManifest) {
                    if (manifestBytes != null) {
                        throw invalid("DUPLICATE_MANIFEST", "Package has multiple manifests");
                    }
                    manifestBytes = manifestOutput.toByteArray();
                } else {
                    archiveFiles.put(path, new ArchiveFile(fileSize, toHex(digest.digest())));
                }
            }

            // Drain trailing bytes through the bounded stream so oversized archives
            // cannot hide data after the last local file header.
            while (bounded.read(buffer) != -1) {
                // Counting and enforcing the compressed archive limit is sufficient.
            }
        } catch (ValidationException exception) {
            throw exception;
        } catch (IOException exception) {
            if (bounded.exceeded()) {
                throw invalid("ARCHIVE_TOO_LARGE", "Compressed package exceeds the size limit");
            }
            throw invalid("INVALID_ARCHIVE", "Package is not a valid supported ZIP archive");
        }

        if (manifestBytes == null) {
            throw invalid("MISSING_MANIFEST", "Package manifest is missing");
        }

        String manifestText;
        try {
            manifestText = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(manifestBytes)).toString();
        } catch (CharacterCodingException exception) {
            throw invalid("INVALID_MANIFEST_ENCODING", "Manifest must be valid UTF-8");
        }

        final Object parsed;
        try {
            parsed = StrictJsonParser.parse(manifestText);
        } catch (StrictJsonParser.ParseException exception) {
            throw invalid("INVALID_MANIFEST_JSON", "Manifest JSON is invalid or ambiguous");
        }

        Manifest manifest = validateManifest(parsed);
        if (manifest.files.size() != archiveFiles.size()) {
            throw invalid("FILE_INVENTORY_MISMATCH", "Manifest file inventory does not match archive");
        }
        for (FileRecord record : manifest.files) {
            ArchiveFile actual = archiveFiles.get(record.path);
            if (actual == null || actual.size != record.size
                    || !actual.sha256.equals(record.sha256)) {
                throw invalid("FILE_HASH_MISMATCH", "Package file does not match manifest inventory");
            }
        }
        if (!archiveFiles.containsKey(manifest.entryPath)) {
            throw invalid("MISSING_ENTRY", "Plugin entry file is missing");
        }

        return new Result(manifest, totalExpanded);
    }

    private Manifest validateManifest(Object parsed) throws ValidationException {
        Map<String, Object> root = object(parsed, "manifest");
        onlyKeys(root, "manifestVersion", "id", "version", "name", "description",
                "publisher", "entry", "runtime", "apiCompatibility",
                "requestedCapabilities", "dependencies", "files", "dataSchemaVersion",
                "signature");

        if (integer(root.get("manifestVersion"), "manifestVersion") != 1) {
            throw invalid("UNSUPPORTED_MANIFEST", "Manifest version is not supported");
        }

        String id = string(root.get("id"), "id", 128);
        requireMatch(PLUGIN_ID, id, "INVALID_PLUGIN_ID", "Plugin ID is invalid");
        String version = string(root.get("version"), "version", 64);
        requireSemver(version, "version");
        String name = string(root.get("name"), "name", 80);
        String description = string(root.get("description"), "description", 500);

        Map<String, Object> publisher = object(root.get("publisher"), "publisher");
        onlyKeys(publisher, "id", "displayName");
        String publisherId = string(publisher.get("id"), "publisher.id", 128);
        requireMatch(PLUGIN_ID, publisherId, "INVALID_PUBLISHER_ID", "Publisher ID is invalid");
        String publisherName = string(publisher.get("displayName"), "publisher.displayName", 80);

        String entryPath = validatePath(string(root.get("entry"), "entry", 240));
        if (!entryPath.startsWith("plugin/") || !entryPath.endsWith(".js")) {
            throw invalid("INVALID_ENTRY", "Plugin entry must be a JavaScript file under plugin/");
        }

        Map<String, Object> runtime = object(root.get("runtime"), "runtime");
        onlyKeys(runtime, "name", "apiVersion");
        if (!"extenza-js".equals(string(runtime.get("name"), "runtime.name", 40))
                || !"1".equals(string(runtime.get("apiVersion"), "runtime.apiVersion", 20))) {
            throw invalid("UNSUPPORTED_RUNTIME", "Plugin runtime is not supported");
        }

        Map<String, Object> compatibility = object(
                root.get("apiCompatibility"), "apiCompatibility");
        onlyKeys(compatibility, "minimum", "maximumExclusive");
        String minimum = string(compatibility.get("minimum"), "apiCompatibility.minimum", 64);
        String maximum = string(compatibility.get("maximumExclusive"),
                "apiCompatibility.maximumExclusive", 64);
        requireSemver(minimum, "apiCompatibility.minimum");
        requireSemver(maximum, "apiCompatibility.maximumExclusive");
        if (compareSemver(minimum, maximum) >= 0) {
            throw invalid("INVALID_API_RANGE", "Plugin API compatibility range is invalid");
        }

        List<CapabilityRequest> capabilities = validateCapabilities(root.get("requestedCapabilities"));
        List<Dependency> dependencies = validateDependencies(root.get("dependencies"), id);
        List<FileRecord> files = validateFiles(root.get("files"));
        int dataSchemaVersion = integer(root.get("dataSchemaVersion"), "dataSchemaVersion");
        SignatureRecord signature = root.containsKey("signature")
                ? validateSignature(root.get("signature")) : null;
        if (dataSchemaVersion < 1) {
            throw invalid("INVALID_DATA_SCHEMA", "Data schema version must be positive");
        }

        Set<String> paths = new HashSet<>();
        for (FileRecord file : files) paths.add(file.path);
        if (!paths.contains(entryPath)) {
            throw invalid("MISSING_ENTRY", "Plugin entry is not declared in the file inventory");
        }

        return new Manifest(id, version, name, description, publisherId,
                publisherName, entryPath, minimum, maximum, capabilities,
                dependencies, files, dataSchemaVersion, signature);
    }

    private SignatureRecord validateSignature(Object value) throws ValidationException {
        Map<String, Object> signature = object(value, "signature");
        onlyKeys(signature, "algorithm", "keyFingerprint", "publicKey", "value");
        String algorithm = string(signature.get("algorithm"), "signature.algorithm", 40);
        if (!"SHA256withECDSA".equals(algorithm)) {
            throw invalid("UNSUPPORTED_SIGNATURE", "Package signature algorithm is not supported");
        }
        String fingerprint = string(signature.get("keyFingerprint"),
                "signature.keyFingerprint", 64);
        requireMatch(SHA256, fingerprint, "INVALID_SIGNATURE_KEY",
                "Publisher key fingerprint is invalid");
        String encodedPublicKey = string(signature.get("publicKey"),
                "signature.publicKey", 5500);
        final byte[] publicKey;
        try {
            publicKey = java.util.Base64.getUrlDecoder().decode(encodedPublicKey);
        } catch (IllegalArgumentException exception) {
            throw invalid("INVALID_PUBLIC_KEY_ENCODING", "Publisher public key encoding is invalid");
        }
        if (publicKey.length < 1 || publicKey.length > 4096
                || !java.util.Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(publicKey).equals(encodedPublicKey)) {
            throw invalid("INVALID_PUBLIC_KEY_ENCODING", "Publisher public key encoding is invalid");
        }
        try {
            if (!PluginPackageSignatureVerifier.fingerprint(publicKey).equals(fingerprint)) {
                throw invalid("PUBLIC_KEY_FINGERPRINT_MISMATCH",
                        "Publisher public key does not match its fingerprint");
            }
        } catch (IOException exception) {
            throw invalid("INVALID_PUBLIC_KEY_ENCODING", "Publisher public key is invalid");
        }
        String encoded = string(signature.get("value"), "signature.value", 256);
        final byte[] bytes;
        try {
            bytes = java.util.Base64.getUrlDecoder().decode(encoded);
        } catch (IllegalArgumentException exception) {
            throw invalid("INVALID_SIGNATURE_ENCODING", "Package signature encoding is invalid");
        }
        if (bytes.length < 8 || bytes.length > 80
                || !java.util.Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(bytes).equals(encoded)) {
            throw invalid("INVALID_SIGNATURE_ENCODING", "Package signature encoding is invalid");
        }
        return new SignatureRecord(algorithm, fingerprint, publicKey, bytes);
    }

    private List<CapabilityRequest> validateCapabilities(Object value)
            throws ValidationException {
        List<Object> array = array(value, "requestedCapabilities", 32);
        List<CapabilityRequest> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Object item : array) {
            Map<String, Object> capability = object(item, "capability");
            onlyKeys(capability, "id", "version", "reason");
            String id = string(capability.get("id"), "capability.id", 128);
            requireMatch(CAPABILITY_ID, id, "INVALID_CAPABILITY", "Capability ID is invalid");
            if (!ids.add(id)) throw invalid("DUPLICATE_CAPABILITY", "Capability is duplicated");
            int version = integer(capability.get("version"), "capability.version");
            if (version < 1) throw invalid("INVALID_CAPABILITY", "Capability version is invalid");
            if (!capabilityRegistry.supports(id, version)) {
                throw invalid("UNSUPPORTED_CAPABILITY",
                        "Capability is not supported by this host API version");
            }
            String reason = string(capability.get("reason"), "capability.reason", 200);
            result.add(new CapabilityRequest(id, version, reason));
        }
        return result;
    }

    private List<Dependency> validateDependencies(Object value, String ownId)
            throws ValidationException {
        List<Object> array = array(value, "dependencies", 32);
        List<Dependency> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Object item : array) {
            Map<String, Object> dependency = object(item, "dependency");
            onlyKeys(dependency, "id", "minimumVersion", "maximumExclusive");
            String id = string(dependency.get("id"), "dependency.id", 128);
            requireMatch(PLUGIN_ID, id, "INVALID_DEPENDENCY", "Dependency ID is invalid");
            if (id.equals(ownId) || !ids.add(id)) {
                throw invalid("INVALID_DEPENDENCY", "Dependency is duplicated or self-referential");
            }
            String minimum = string(dependency.get("minimumVersion"),
                    "dependency.minimumVersion", 64);
            String maximum = string(dependency.get("maximumExclusive"),
                    "dependency.maximumExclusive", 64);
            requireSemver(minimum, "dependency.minimumVersion");
            requireSemver(maximum, "dependency.maximumExclusive");
            if (compareSemver(minimum, maximum) >= 0) {
                throw invalid("INVALID_DEPENDENCY_RANGE", "Dependency version range is invalid");
            }
            result.add(new Dependency(id, minimum, maximum));
        }
        return result;
    }

    private List<FileRecord> validateFiles(Object value) throws ValidationException {
        List<Object> array = array(value, "files", MAX_ENTRIES - 1);
        if (array.isEmpty()) throw invalid("EMPTY_FILE_INVENTORY", "Plugin has no files");
        List<FileRecord> result = new ArrayList<>();
        Set<String> paths = new HashSet<>();
        for (Object item : array) {
            Map<String, Object> file = object(item, "file");
            onlyKeys(file, "path", "size", "sha256");
            String path = validatePath(string(file.get("path"), "file.path", 240));
            if (!path.startsWith("plugin/")) {
                throw invalid("INVALID_FILE_PATH", "Plugin payload files must be under plugin/");
            }
            String key = path.toLowerCase(Locale.ROOT);
            if (!paths.add(key)) throw invalid("DUPLICATE_FILE", "Manifest file path is duplicated");
            long size = longInteger(file.get("size"), "file.size");
            if (size < 0 || size > MAX_FILE_BYTES) {
                throw invalid("FILE_TOO_LARGE", "Manifest file size is outside the allowed range");
            }
            String sha256 = string(file.get("sha256"), "file.sha256", 64);
            requireMatch(SHA256, sha256, "INVALID_HASH", "File SHA-256 is invalid");
            result.add(new FileRecord(path, size, sha256));
        }
        return result;
    }

    private String validatePath(String raw) throws ValidationException {
        if (raw == null || raw.isEmpty() || raw.startsWith("/") || raw.indexOf('\\') >= 0
                || raw.indexOf(':') >= 0 || !Normalizer.isNormalized(raw, Normalizer.Form.NFC)
                || !raw.matches("[A-Za-z0-9._/-]+")) {
            throw invalid("INVALID_PATH", "Package path is invalid");
        }
        String[] parts = raw.split("/", -1);
        if (parts.length > 8) throw invalid("PATH_TOO_DEEP", "Package path is too deep");
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..") || part.length() > 100) {
                throw invalid("INVALID_PATH", "Package path contains an invalid segment");
            }
        }
        return raw;
    }

    private Map<String, Object> object(Object value, String field) throws ValidationException {
        if (!(value instanceof Map)) throw invalid("INVALID_FIELD", field + " must be an object");
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) value;
        return result;
    }

    private List<Object> array(Object value, String field, int maximum)
            throws ValidationException {
        if (!(value instanceof List)) throw invalid("INVALID_FIELD", field + " must be an array");
        @SuppressWarnings("unchecked")
        List<Object> result = (List<Object>) value;
        if (result.size() > maximum) throw invalid("FIELD_TOO_LARGE", field + " has too many items");
        return result;
    }

    private String string(Object value, String field, int maximum)
            throws ValidationException {
        if (!(value instanceof String)) throw invalid("INVALID_FIELD", field + " must be a string");
        String result = (String) value;
        if (result.trim().isEmpty() || result.length() > maximum) {
            throw invalid("INVALID_FIELD", field + " is empty or too long");
        }
        return result;
    }

    private long longInteger(Object value, String field) throws ValidationException {
        if (!(value instanceof Long)) throw invalid("INVALID_FIELD", field + " must be an integer");
        return (Long) value;
    }

    private int integer(Object value, String field) throws ValidationException {
        long result = longInteger(value, field);
        if (result < Integer.MIN_VALUE || result > Integer.MAX_VALUE) {
            throw invalid("INVALID_FIELD", field + " is outside the allowed range");
        }
        return (int) result;
    }

    private void onlyKeys(Map<String, Object> object, String... allowed)
            throws ValidationException {
        Set<String> permitted = new HashSet<>(Arrays.asList(allowed));
        for (String key : object.keySet()) {
            if (!permitted.contains(key)) {
                throw invalid("UNKNOWN_FIELD", "Manifest contains an unknown field");
            }
        }
    }

    private void requireSemver(String value, String field) throws ValidationException {
        if (!SEMVER.matcher(value).matches()) {
            throw invalid("INVALID_VERSION", field + " must be a stable semantic version");
        }
    }

    private void requireMatch(Pattern pattern, String value, String code, String message)
            throws ValidationException {
        if (!pattern.matcher(value).matches()) throw invalid(code, message);
    }

    private int compareSemver(String left, String right) throws ValidationException {
        requireSemver(left, "version");
        requireSemver(right, "version");
        String[] a = left.split("\\.");
        String[] b = right.split("\\.");
        for (int i = 0; i < 3; i++) {
            int comparison = new BigInteger(a[i]).compareTo(new BigInteger(b[i]));
            if (comparison != 0) return comparison;
        }
        return 0;
    }

    private MessageDigest newSha256() throws ValidationException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw invalid("HASH_UNAVAILABLE", "SHA-256 is unavailable");
        }
    }

    private String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(Character.forDigit((value >>> 4) & 0xf, 16));
            result.append(Character.forDigit(value & 0xf, 16));
        }
        return result.toString();
    }

    private ValidationException invalid(String code, String message) {
        return new ValidationException(code, message);
    }

    private static final class ArchiveFile {
        final long size;
        final String sha256;

        ArchiveFile(long size, String sha256) {
            this.size = size;
            this.sha256 = sha256;
        }
    }

    private static final class BoundedInputStream extends FilterInputStream {
        private final long maximum;
        private long count;
        private boolean exceeded;

        BoundedInputStream(InputStream input, long maximum) {
            super(input);
            this.maximum = maximum;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value >= 0) addCount(1);
            return value;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            int read = super.read(bytes, offset, length);
            if (read > 0) addCount(read);
            return read;
        }

        private void addCount(int amount) throws IOException {
            count += amount;
            if (count > maximum) {
                exceeded = true;
                throw new IOException("Compressed archive limit exceeded");
            }
        }

        boolean exceeded() {
            return exceeded;
        }
    }

    public static final class ValidationException extends Exception {
        private final String code;

        ValidationException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }

    public static final class Result {
        private final Manifest manifest;
        private final long expandedBytes;

        Result(Manifest manifest, long expandedBytes) {
            this.manifest = manifest;
            this.expandedBytes = expandedBytes;
        }

        public String getPluginId() { return manifest.id; }
        public String getVersion() { return manifest.version; }
        public String getName() { return manifest.name; }
        public String getPublisherId() { return manifest.publisherId; }
        public String getPublisherName() { return manifest.publisherName; }
        public String getEntryPath() { return manifest.entryPath; }
        public int getDataSchemaVersion() { return manifest.dataSchemaVersion; }
        public int getFileCount() { return manifest.files.size(); }
        public int getCapabilityCount() { return manifest.capabilities.size(); }
        public int getDependencyCount() { return manifest.dependencies.size(); }
        public long getExpandedBytes() { return expandedBytes; }
        public boolean isPublisherVerified() { return false; }
        public boolean requiresExplicitUserTrust() { return true; }
        public boolean hasSignature() { return manifest.signature != null; }
        public String getSignatureAlgorithm() {
            return manifest.signature == null ? null : manifest.signature.algorithm;
        }
        public String getPublisherKeyFingerprint() {
            if (manifest.signature != null) return manifest.signature.keyFingerprint;
            try {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                updateIdentity(digest, "EXTENZA-PERSONAL-USE-UNSIGNED-V1");
                updateIdentity(digest, manifest.id);
                updateIdentity(digest, manifest.version);
                updateIdentity(digest, manifest.publisherId);
                updateIdentity(digest, manifest.entryPath);
                for (FileRecord file : manifest.files) {
                    updateIdentity(digest, file.path);
                    updateIdentity(digest, Long.toString(file.size));
                    updateIdentity(digest, file.sha256);
                }
                StringBuilder out = new StringBuilder(64);
                for (byte value : digest.digest()) {
                    out.append(Character.forDigit((value >>> 4) & 15, 16));
                    out.append(Character.forDigit(value & 15, 16));
                }
                return out.toString();
            } catch (NoSuchAlgorithmException impossible) {
                throw new IllegalStateException("SHA-256 is unavailable", impossible);
            }
        }
        private void updateIdentity(MessageDigest digest, String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            digest.update((byte) (bytes.length >>> 24));
            digest.update((byte) (bytes.length >>> 16));
            digest.update((byte) (bytes.length >>> 8));
            digest.update((byte) bytes.length);
            digest.update(bytes);
        }
        public byte[] getSignatureBytes() {
            return manifest.signature == null ? null : manifest.signature.value.clone();
        }
        public byte[] getPublisherPublicKey() {
            return manifest.signature == null ? null : manifest.signature.publicKey.clone();
        }
        public byte[] getSignaturePayload() throws IOException {
            if (manifest.signature == null) throw new IOException("Package is unsigned");
            return canonicalSignaturePayload(manifest);
        }
        public List<CapabilityRequest> getCapabilities() {
            return Collections.unmodifiableList(manifest.capabilities);
        }
        public List<FileRecord> getFiles() {
            return Collections.unmodifiableList(manifest.files);
        }
    }

    private static final class Manifest {
        final String id;
        final String version;
        final String name;
        final String description;
        final String publisherId;
        final String publisherName;
        final String entryPath;
        final String minimumApi;
        final String maximumApiExclusive;
        final List<CapabilityRequest> capabilities;
        final List<Dependency> dependencies;
        final List<FileRecord> files;
        final int dataSchemaVersion;
        final SignatureRecord signature;

        Manifest(String id, String version, String name, String description,
                 String publisherId, String publisherName, String entryPath,
                 String minimumApi, String maximumApiExclusive,
                 List<CapabilityRequest> capabilities, List<Dependency> dependencies,
                 List<FileRecord> files, int dataSchemaVersion, SignatureRecord signature) {
            this.id = id;
            this.version = version;
            this.name = name;
            this.description = description;
            this.publisherId = publisherId;
            this.publisherName = publisherName;
            this.entryPath = entryPath;
            this.minimumApi = minimumApi;
            this.maximumApiExclusive = maximumApiExclusive;
            this.capabilities = capabilities;
            this.dependencies = dependencies;
            this.files = files;
            this.dataSchemaVersion = dataSchemaVersion;
            this.signature = signature;
        }
    }

    private static final class SignatureRecord {
        final String algorithm;
        final String keyFingerprint;
        final byte[] publicKey;
        final byte[] value;
        SignatureRecord(String algorithm, String keyFingerprint, byte[] publicKey, byte[] value) {
            this.algorithm = algorithm;
            this.keyFingerprint = keyFingerprint;
            this.publicKey = publicKey.clone();
            this.value = value.clone();
        }
    }

    private static byte[] canonicalSignaturePayload(Manifest manifest) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        java.io.DataOutputStream out = new java.io.DataOutputStream(bytes);
        writeCanonicalField(out, "EXTENZA-PLUGIN-SIGNATURE-V1");
        writeCanonicalField(out, manifest.signature.algorithm);
        writeCanonicalField(out, manifest.signature.keyFingerprint);
        writeCanonicalField(out, manifest.id);
        writeCanonicalField(out, manifest.version);
        writeCanonicalField(out, manifest.name);
        writeCanonicalField(out, manifest.description);
        writeCanonicalField(out, manifest.publisherId);
        writeCanonicalField(out, manifest.publisherName);
        writeCanonicalField(out, manifest.entryPath);
        writeCanonicalField(out, manifest.minimumApi);
        writeCanonicalField(out, manifest.maximumApiExclusive);
        out.writeInt(manifest.dataSchemaVersion);
        List<CapabilityRequest> capabilities = new ArrayList<>(manifest.capabilities);
        capabilities.sort((a, b) -> a.id.compareTo(b.id));
        out.writeInt(capabilities.size());
        for (CapabilityRequest item : capabilities) {
            writeCanonicalField(out, item.id);
            out.writeInt(item.version);
            writeCanonicalField(out, item.reason);
        }
        List<Dependency> dependencies = new ArrayList<>(manifest.dependencies);
        dependencies.sort((a, b) -> a.id.compareTo(b.id));
        out.writeInt(dependencies.size());
        for (Dependency item : dependencies) {
            writeCanonicalField(out, item.id);
            writeCanonicalField(out, item.minimumVersion);
            writeCanonicalField(out, item.maximumExclusive);
        }
        List<FileRecord> files = new ArrayList<>(manifest.files);
        files.sort((a, b) -> a.path.compareTo(b.path));
        out.writeInt(files.size());
        for (FileRecord item : files) {
            writeCanonicalField(out, item.path);
            out.writeLong(item.size);
            writeCanonicalField(out, item.sha256);
        }
        out.flush();
        return bytes.toByteArray();
    }

    private static void writeCanonicalField(java.io.DataOutputStream out, String value)
            throws IOException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(encoded.length);
        out.write(encoded);
    }

    public static final class CapabilityRequest {
        private final String id;
        private final int version;
        private final String reason;

        CapabilityRequest(String id, int version, String reason) {
            this.id = id;
            this.version = version;
            this.reason = reason;
        }

        public String getId() { return id; }
        public int getVersion() { return version; }
        public String getReason() { return reason; }
    }

    public static final class FileRecord {
        private final String path;
        private final long size;
        private final String sha256;

        FileRecord(String path, long size, String sha256) {
            this.path = path;
            this.size = size;
            this.sha256 = sha256;
        }

        public String getPath() { return path; }
        public long getSize() { return size; }
        public String getSha256() { return sha256; }
    }

    private static final class Dependency {
        final String id;
        final String minimumVersion;
        final String maximumExclusive;

        Dependency(String id, String minimumVersion, String maximumExclusive) {
            this.id = id;
            this.minimumVersion = minimumVersion;
            this.maximumExclusive = maximumExclusive;
        }
    }
}
