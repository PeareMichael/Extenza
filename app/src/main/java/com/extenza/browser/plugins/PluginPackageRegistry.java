package com.extenza.browser.plugins;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.charset.*;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

/** Persistent fail-closed registry reconstructed from host-owned install records. */
public final class PluginPackageRegistry {
    private static final Object LOCK = new Object();
    private static final String SIGNED_ARCHIVE = ".extenza-signed-package";
    private static final String UNSIGNED_ARCHIVE = ".extenza-unsigned-package";
    private static final String UNSIGNED_FINGERPRINT = "0000000000000000000000000000000000000000000000000000000000000000";
    private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern VERSION = Pattern.compile("^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");
    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");

    private final Path root;
    private final PluginPackageValidator validator;
    private final PluginPackageSignatureVerifier signatureVerifier;
    private final PluginLifecycleStore lifecycleStore;

    public PluginPackageRegistry(File privateRoot) throws IOException {
        this(privateRoot, null, null, null);
    }

    public PluginPackageRegistry(File privateRoot, PluginPackageValidator validator,
                                 PluginPackageSignatureVerifier signatureVerifier)
            throws IOException {
        this(privateRoot, validator, signatureVerifier, null);
    }

    public PluginPackageRegistry(File privateRoot, PluginPackageValidator validator,
                                 PluginPackageSignatureVerifier signatureVerifier,
                                 PluginLifecycleStore lifecycleStore) throws IOException {
        if (lifecycleStore != null && validator == null) {
            throw new IllegalArgumentException("Validator is required for lifecycle recovery");
        }
        if (privateRoot == null || Files.isSymbolicLink(privateRoot.toPath())) {
            throw new IOException("Unsafe plugin root");
        }
        if (!privateRoot.exists() && !privateRoot.mkdirs()) {
            throw new IOException("Cannot create plugin root");
        }
        if (!privateRoot.isDirectory()) throw new IOException("Plugin root is not a directory");
        root = privateRoot.getCanonicalFile().toPath();
        this.validator = validator;
        this.signatureVerifier = signatureVerifier;
        this.lifecycleStore = lifecycleStore;
    }

    public ScanResult scan() throws IOException {
        synchronized (LOCK) {
            List<InstalledPackage> installed = new ArrayList<>();
            List<String> issues = new ArrayList<>();
            File[] directories = root.toFile().listFiles();
            if (directories == null) throw new IOException("Cannot enumerate plugin root");
            for (File directory : directories) {
                String id = directory.getName();
                if (id.startsWith(".incoming-") || id.startsWith(".staging-")
                        || id.startsWith(".removing-")) continue;
                if (!ID.matcher(id).matches()) {
                    issues.add("Unexpected registry entry: " + id);
                    continue;
                }
                try {
                    installed.add(read(directory.toPath(), id, true));
                } catch (IOException exception) {
                    issues.add(id + ": " + (exception.getMessage() == null
                            ? "invalid package" : exception.getMessage()));
                }
            }
            return new ScanResult(installed, issues);
        }
    }

    public void uninstall(String id) throws IOException {
        if (id == null || !ID.matcher(id).matches()) throw new IOException("Invalid plugin ID");
        synchronized (LOCK) {
            Path source = root.resolve(id);
            InstalledPackage item = read(source, id, false);
            if (item.enabled) throw new IOException("Active plugins must be stopped before removal");
            if (lifecycleStore != null) lifecycleStore.remove(id, item.version);
            Path tombstone = root.resolve(".removing-" + id + "-" + System.nanoTime());
            try {
                Files.move(source, tombstone, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic removal unavailable", exception);
            }
            deleteTree(tombstone);
        }
    }

    private InstalledPackage read(Path plugin, String id, boolean attestPublisher)
            throws IOException {
        if (Files.isSymbolicLink(plugin) || !Files.isDirectory(plugin)) {
            throw new IOException("Unsafe plugin directory");
        }
        File[] versions = plugin.toFile().listFiles();
        if (versions == null || versions.length != 1) {
            throw new IOException("Expected exactly one installed version");
        }
        Path directory = versions[0].toPath();
        String version = versions[0].getName();
        if (!VERSION.matcher(version).matches() || Files.isSymbolicLink(directory)
                || !Files.isDirectory(directory)) {
            throw new IOException("Invalid version directory");
        }

        Path recordFile = directory.resolve(".extenza-install-record");
        if (Files.isSymbolicLink(recordFile) || !Files.isRegularFile(recordFile)
                || Files.size(recordFile) < 1 || Files.size(recordFile) > 65536) {
            throw new IOException("Invalid install record");
        }
        final String recordText;
        try {
            recordText = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(Files.readAllBytes(recordFile))).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Invalid record encoding");
        }

        Map<String, String> record = new HashMap<>();
        for (String line : recordText.split("\\n", -1)) {
            if (line.isEmpty()) continue;
            int separator = line.indexOf('=');
            if (separator < 1 || record.put(line.substring(0, separator),
                    line.substring(separator + 1)) != null) {
                throw new IOException("Ambiguous install record");
            }
        }

        String format = required(record, "format");
        boolean signedInstall = "3".equals(format);
        boolean unsignedRecoverable = "4".equals(format);
        if ((!signedInstall && !unsignedRecoverable && !"2".equals(format))
                || !id.equals(record.get("id"))
                || !version.equals(record.get("version"))
                || !"false".equals(record.get("enabled"))
                || !Boolean.toString(signedInstall).equals(record.get("publisherVerified"))) {
            throw new IOException("Install record identity/state mismatch");
        }

        String publisher = required(record, "publisherId");
        if (!ID.matcher(publisher).matches()) throw new IOException("Invalid publisher ID");
        String name = decode(required(record, "name64"));
        String publisherName = decode(required(record, "publisherName64"));
        String entry = decode(required(record, "entry64"));
        int count = integer(required(record, "fileCount"));
        long expanded = number(required(record, "expandedBytes"));
        if (count < 1 || count > PluginPackageValidator.MAX_ENTRIES
                || expanded < 0 || expanded > PluginPackageValidator.MAX_TOTAL_EXPANDED_BYTES) {
            throw new IOException("Inventory bounds invalid");
        }

        Map<String, Entry> expected = new HashMap<>();
        long sum = 0;
        for (int index = 0; index < count; index++) {
            String[] fields = required(record, "file." + index).split("\\|", -1);
            if (fields.length != 3) throw new IOException("Malformed inventory entry");
            String path = decode(fields[0]);
            long size = number(fields[1]);
            if (!safePath(path) || size < 0 || size > PluginPackageValidator.MAX_FILE_BYTES
                    || !HASH.matcher(fields[2]).matches()
                    || expected.put(path, new Entry(size, fields[2])) != null) {
                throw new IOException("Invalid inventory entry");
            }
            sum += size;
        }
        int expectedRecordFields = signedInstall || unsignedRecoverable ? 14 + count : 11 + count;
        if (record.size() != expectedRecordFields || sum != expanded
                || !expected.containsKey(entry)) {
            throw new IOException("Inventory totals/fields mismatch");
        }

        for (Map.Entry<String, Entry> item : expected.entrySet()) {
            Path file = directory.resolve(item.getKey()).normalize();
            Entry metadata = item.getValue();
            if (!file.startsWith(directory) || !safeFile(directory, file)
                    || Files.size(file) != metadata.size || !hash(file).equals(metadata.hash)) {
                throw new IOException("Package payload integrity mismatch");
            }
        }

        Set<String> actual = new HashSet<>();
        Files.walkFileTree(directory, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path path,
                    BasicFileAttributes attributes) throws IOException {
                if (attributes.isSymbolicLink()) throw new IOException("Symlink in package");
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path path,
                    BasicFileAttributes attributes) throws IOException {
                if (attributes.isSymbolicLink() || !attributes.isRegularFile()) {
                    throw new IOException("Non-regular package file");
                }
                String relative = directory.relativize(path).toString()
                        .replace(File.separatorChar, '/');
                if (!relative.equals(".extenza-install-record")
                        && !relative.equals(SIGNED_ARCHIVE)
                        && !relative.equals(UNSIGNED_ARCHIVE)) actual.add(relative);
                return FileVisitResult.CONTINUE;
            }
        });
        if (!actual.equals(expected.keySet())) throw new IOException("Unexpected package files");
        if (unsignedRecoverable && validator == null) {
            throw new IOException("Unsigned package validator is unavailable");
        }

        boolean publisherVerified = false;
        boolean enabled = false;
        PluginPackageValidator.Result recoveredPackage = null;
        String archiveHash = "";
        String publisherFingerprint = "";
        Path signedArchive = directory.resolve(SIGNED_ARCHIVE);
        Path unsignedArchive = directory.resolve(UNSIGNED_ARCHIVE);
        if (!signedInstall && Files.exists(signedArchive, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Unsigned install contains a signed source archive");
        }
        if (signedInstall || unsignedRecoverable) {
            Path sourceArchive = signedInstall ? signedArchive : unsignedArchive;
            if (Files.exists(signedInstall ? unsignedArchive : signedArchive,
                    LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Package contains conflicting source archive types");
            }
            if (Files.isSymbolicLink(sourceArchive) || !Files.isRegularFile(sourceArchive)) {
                throw new IOException("Stored source archive is missing or unsafe");
            }
            long archiveBytes = number(required(record, "archiveBytes"));
            archiveHash = required(record, "archiveSha256");
            publisherFingerprint = required(record, "publisherFingerprint");
            if (!(signedInstall ? HASH.matcher(publisherFingerprint).matches()
                            : UNSIGNED_FINGERPRINT.equals(publisherFingerprint))
                    || archiveBytes < 1 || archiveBytes > PluginPackageValidator.MAX_ARCHIVE_BYTES
                    || !HASH.matcher(archiveHash).matches()
                    || Files.size(sourceArchive) != archiveBytes
                    || !hash(sourceArchive).equals(archiveHash)) {
                throw new IOException("Stored source archive identity/integrity mismatch");
            }
            if (validator == null) {
                if (attestPublisher || lifecycleStore != null) {
                    throw new IOException("Package validator is required for source package recovery");
                }
            } else {
                final PluginPackageValidator.Result signedPackage;
                try (InputStream input = new FileInputStream(sourceArchive.toFile())) {
                    signedPackage = validator.validate(input);
                } catch (PluginPackageValidator.ValidationException exception) {
                    throw new IOException("Stored source package is invalid", exception);
                }
                if (!id.equals(signedPackage.getPluginId())
                        || !version.equals(signedPackage.getVersion())
                        || !publisher.equals(signedPackage.getPublisherId())
                        || !name.equals(signedPackage.getName())
                        || !publisherName.equals(signedPackage.getPublisherName())
                        || !entry.equals(signedPackage.getEntryPath())
                        || (signedInstall && !publisherFingerprint.equals(
                                signedPackage.getPublisherKeyFingerprint()))
                        || signedPackage.getFileCount() != expected.size()) {
                    throw new IOException("Signed archive identity differs from install record");
                }
                long signedPayloadBytes = 0;
                for (PluginPackageValidator.FileRecord file : signedPackage.getFiles()) {
                    Entry installed = expected.get(file.getPath());
                    if (installed == null || installed.size != file.getSize()
                            || !installed.hash.equals(file.getSha256())) {
                        throw new IOException("Installed payload differs from signed archive");
                    }
                    signedPayloadBytes += file.getSize();
                }
                if (signedPayloadBytes != expanded) {
                    throw new IOException("Signed archive payload size differs from install record");
                }
                if (signedInstall && attestPublisher) {
                    if (signatureVerifier == null) {
                        throw new IOException("Publisher trust services are unavailable for signed package recovery");
                    }
                    PluginPackageSignatureVerifier.Result verification =
                            signatureVerifier.verify(signedPackage);
                    if (!verification.isVerified()) {
                        throw new IOException("Publisher signature is not currently trusted: "
                                + verification.getStatus().name());
                    }
                    publisherVerified = true;
                }
                recoveredPackage = signedPackage;
            }
            if (lifecycleStore != null && (signedInstall || unsignedRecoverable)) {
                PluginLifecycleStore.LifecycleRecord lifecycle = lifecycleStore.find(
                        id, version, publisherFingerprint, archiveHash);
                enabled = lifecycle != null && lifecycle.isEnabled();
            }
        }

        return new InstalledPackage(id, version, name, publisher, publisherName,
                entry, count, expanded, directory.toFile(), publisherVerified, enabled,
                publisherFingerprint, archiveHash, recoveredPackage);
    }

    private boolean safePath(String value) {
        if (value == null || !value.startsWith("plugin/") || value.startsWith("/")
                || value.contains("\\") || value.contains(":")) return false;
        String[] parts = value.split("/", -1);
        if (parts.length < 2 || parts.length > 8) return false;
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
            for (char c : part.toCharArray()) {
                if (!(c >= 'a' && c <= 'z') && !(c >= 'A' && c <= 'Z')
                        && !(c >= '0' && c <= '9') && c != '.' && c != '_' && c != '-') {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean safeFile(Path base, Path file) throws IOException {
        Path current = base;
        for (Path part : base.relativize(file)) {
            current = current.resolve(part);
            if (Files.isSymbolicLink(current)) return false;
        }
        return Files.isRegularFile(file);
    }

    private String decode(String value) throws IOException {
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(value);
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (IllegalArgumentException | CharacterCodingException exception) {
            throw new IOException("Bad record encoding");
        }
    }

    private String required(Map<String, String> values, String key) throws IOException {
        String value = values.get(key);
        if (value == null) throw new IOException("Missing " + key);
        return value;
    }

    private long number(String value) throws IOException {
        try {
            if (value == null || value.isEmpty() || value.length() > 19
                    || (value.length() > 1 && value.charAt(0) == '0')) {
                throw new NumberFormatException();
            }
            return Long.parseLong(value);
        } catch (RuntimeException exception) {
            throw new IOException("Invalid record number");
        }
    }

    private int integer(String value) throws IOException {
        long parsed = number(value);
        if (parsed < 1 || parsed > Integer.MAX_VALUE) throw new IOException("Invalid record integer");
        return (int) parsed;
    }

    private String hash(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            }
            StringBuilder output = new StringBuilder(64);
            for (byte value : digest.digest()) {
                output.append(Character.forDigit((value >>> 4) & 15, 16));
                output.append(Character.forDigit(value & 15, 16));
            }
            return output.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 unavailable", exception);
        }
    }

    private void deleteTree(Path path) throws IOException {
        Files.walkFileTree(path, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path directory,
                    BasicFileAttributes attributes) throws IOException {
                if (attributes.isSymbolicLink()) throw new IOException("Symlink in removal tree");
                directory.toFile().setWritable(true, true);
                directory.toFile().setExecutable(true, true);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file,
                    BasicFileAttributes attributes) throws IOException {
                file.toFile().setWritable(true, true);
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path directory,
                    IOException exception) throws IOException {
                if (exception != null) throw exception;
                directory.toFile().setWritable(true, true);
                directory.toFile().setExecutable(true, true);
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static final class Entry {
        final long size;
        final String hash;
        Entry(long size, String hash) { this.size = size; this.hash = hash; }
    }

    public static final class InstalledPackage {
        private final String id, version, name, publisherId, publisherName, entry;
        private final int count;
        private final long bytes;
        private final File directory;
        private final boolean enabled;
        private final boolean verified;
        private final String publisherFingerprint;
        private final String archiveSha256;
        private final PluginPackageValidator.Result validatedPackage;

        InstalledPackage(String id, String version, String name, String publisherId,
                         String publisherName, String entry, int count, long bytes,
                         File directory, boolean verified, boolean enabled,
                         String publisherFingerprint, String archiveSha256,
                         PluginPackageValidator.Result validatedPackage) {
            this.id = id;
            this.version = version;
            this.name = name;
            this.publisherId = publisherId;
            this.publisherName = publisherName;
            this.entry = entry;
            this.count = count;
            this.bytes = bytes;
            this.directory = directory;
            this.verified = verified;
            this.enabled = enabled;
            this.publisherFingerprint = publisherFingerprint;
            this.archiveSha256 = archiveSha256;
            this.validatedPackage = validatedPackage;
        }
        public String getId() { return id; }
        public String getVersion() { return version; }
        public String getName() { return name; }
        public String getPublisherId() { return publisherId; }
        public String getPublisherName() { return publisherName; }
        public String getEntryPath() { return entry; }
        public int getFileCount() { return count; }
        public long getExpandedBytes() { return bytes; }
        public File getDirectory() { return directory; }
        public boolean isEnabled() { return enabled; }
        public String getPublisherFingerprint() { return publisherFingerprint; }
        public String getArchiveSha256() { return archiveSha256; }
        public boolean isPublisherVerified() { return verified; }
        public PluginPackageValidator.Result getValidatedPackage() {
            if (validatedPackage == null) {
                throw new IllegalStateException("Package metadata has not been revalidated");
            }
            if (verified) return validatedPackage;
            if (publisherFingerprint.isEmpty() || UNSIGNED_FINGERPRINT.equals(publisherFingerprint)) {
                return validatedPackage;
            }
            throw new IllegalStateException("Package publisher signature is not currently verified");
        }
        public boolean isUnsigned() {
            return !verified && UNSIGNED_FINGERPRINT.equals(publisherFingerprint)
                    && validatedPackage != null;
        }
    }

    public static final class ScanResult {
        private final List<InstalledPackage> installed;
        private final List<String> issues;
        ScanResult(List<InstalledPackage> installed, List<String> issues) {
            this.installed = Collections.unmodifiableList(installed);
            this.issues = Collections.unmodifiableList(issues);
        }
        public List<InstalledPackage> getInstalled() { return installed; }
        public List<String> getIssues() { return issues; }
    }
}
