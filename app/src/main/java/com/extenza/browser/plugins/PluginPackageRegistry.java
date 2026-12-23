package com.extenza.browser.plugins;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Persistent fail-closed registry. Trusted v3 installs are recovered only by
 * revalidating their preserved signed archive and current publisher pin.
 */
public final class PluginPackageRegistry {
    private static final Object LOCK = new Object();
    private static final Pattern ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern VERSION = Pattern.compile(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");
    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");
    private static final String INSTALL_RECORD = ".extenza-install-record";
    private static final String SIGNED_ARCHIVE = ".extenza-signed-package";

    private final Path root;
    private final PluginPackageValidator validator;
    private final PluginPackageSignatureVerifier signatureVerifier;

    /** Recovers legacy v2 quarantined installs only. */
    public PluginPackageRegistry(File privateRoot) throws IOException {
        this(privateRoot, null, null);
    }

    /** Enables recovery of trusted v3 installs using current publisher trust pins. */
    public PluginPackageRegistry(File privateRoot, PluginPackageValidator validator,
                                 PluginPackageSignatureVerifier signatureVerifier)
            throws IOException {
        if (privateRoot == null || Files.isSymbolicLink(privateRoot.toPath())) {
            throw new IOException("Unsafe plugin root");
        }
        if (!privateRoot.exists() && !privateRoot.mkdirs()) {
            throw new IOException("Cannot create plugin root");
        }
        if (!privateRoot.isDirectory()) throw new IOException("Plugin root is not a directory");
        if ((validator == null) != (signatureVerifier == null)) {
            throw new IllegalArgumentException("Validator and signature verifier must be supplied together");
        }
        root = privateRoot.getCanonicalFile().toPath();
        this.validator = validator;
        this.signatureVerifier = signatureVerifier;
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
                    installed.add(read(directory.toPath(), id));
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
            InstalledPackage item = read(source, id);
            if (item.enabled) throw new IOException("Active packages must be stopped before removal");
            Path tombstone = root.resolve(".removing-" + id + "-" + System.nanoTime());
            try {
                Files.move(source, tombstone, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic removal unavailable", exception);
            }
            deleteTree(tombstone);
        }
    }

    private InstalledPackage read(Path plugin, String id) throws IOException {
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

        Path recordPath = directory.resolve(INSTALL_RECORD);
        if (Files.isSymbolicLink(recordPath) || !Files.isRegularFile(recordPath)
                || Files.size(recordPath) < 1 || Files.size(recordPath) > 65536) {
            throw new IOException("Invalid install record");
        }
        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(Files.readAllBytes(recordPath))).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Invalid record encoding", exception);
        }
        Map<String, String> fields = new HashMap<>();
        for (String line : content.split("\\n", -1)) {
            if (line.isEmpty()) continue;
            int separator = line.indexOf('=');
            if (separator < 1 || fields.put(line.substring(0, separator),
                    line.substring(separator + 1)) != null) {
                throw new IOException("Ambiguous install record");
            }
        }

        String format = required(fields, "format");
        boolean trusted;
        if ("2".equals(format)) trusted = false;
        else if ("3".equals(format)) trusted = true;
        else throw new IOException("Unsupported install record format");
        if (!id.equals(fields.get("id")) || !version.equals(fields.get("version"))
                || !"false".equals(fields.get("enabled"))
                || !Boolean.toString(trusted).equals(fields.get("publisherVerified"))) {
            throw new IOException("Install record identity/state mismatch");
        }

        String publisher = required(fields, "publisherId");
        if (!ID.matcher(publisher).matches()) throw new IOException("Invalid publisher ID");
        String name = decode(required(fields, "name64"));
        String publisherName = decode(required(fields, "publisherName64"));
        String entry = decode(required(fields, "entry64"));
        int count = integer(required(fields, "fileCount"));
        long expanded = number(required(fields, "expandedBytes"));
        if (count < 1 || count > PluginPackageValidator.MAX_ENTRIES
                || expanded < 0 || expanded > PluginPackageValidator.MAX_TOTAL_EXPANDED_BYTES) {
            throw new IOException("Inventory bounds invalid");
        }

        Map<String, Entry> expected = new HashMap<>();
        long total = 0;
        for (int index = 0; index < count; index++) {
            String[] values = required(fields, "file." + index).split("\\|", -1);
            if (values.length != 3) throw new IOException("Malformed inventory entry");
            String filePath = decode(values[0]);
            long size = number(values[1]);
            if (!safePath(filePath) || size < 0
                    || size > PluginPackageValidator.MAX_FILE_BYTES
                    || !HASH.matcher(values[2]).matches()
                    || expected.put(filePath, new Entry(size, values[2])) != null) {
                throw new IOException("Invalid inventory entry");
            }
            total += size;
        }
        int baseFields = trusted ? 13 : 11;
        if (fields.size() != baseFields + count || total != expanded
                || !expected.containsKey(entry)) {
            throw new IOException("Inventory totals/fields mismatch");
        }

        for (Map.Entry<String, Entry> item : expected.entrySet()) {
            Path file = directory.resolve(item.getKey()).normalize();
            Entry expectedFile = item.getValue();
            if (!file.startsWith(directory) || !safeFile(directory, file)
                    || Files.size(file) != expectedFile.size
                    || !hash(file).equals(expectedFile.hash)) {
                throw new IOException("Package payload integrity mismatch");
            }
        }

        PluginPackageValidator.Result validatedPackage = null;
        if (trusted) {
            if (validator == null || signatureVerifier == null) {
                throw new IOException("Trusted package recovery requires publisher trust services");
            }
            Path archive = directory.resolve(SIGNED_ARCHIVE);
            long archiveBytes = number(required(fields, "archiveBytes"));
            String archiveHash = required(fields, "archiveSha256");
            if (archiveBytes < 1 || archiveBytes > PluginPackageValidator.MAX_ARCHIVE_BYTES
                    || !HASH.matcher(archiveHash).matches()
                    || Files.isSymbolicLink(archive) || !Files.isRegularFile(archive)
                    || Files.size(archive) != archiveBytes || !hash(archive).equals(archiveHash)) {
                throw new IOException("Preserved signed archive is missing or changed");
            }
            try (InputStream input = new BufferedInputStream(Files.newInputStream(archive))) {
                validatedPackage = validator.validate(input);
            } catch (PluginPackageValidator.ValidationException exception) {
                throw new IOException("Preserved signed archive failed validation: "
                        + exception.getCode(), exception);
            }
            verifyArchiveMatchesRecord(validatedPackage, id, version, name, publisher,
                    publisherName, entry, expected, expanded);
            PluginPackageSignatureVerifier.Result signature =
                    signatureVerifier.verify(validatedPackage);
            if (!signature.isVerified()) {
                throw new IOException("Publisher trust is no longer valid: " + signature.getStatus());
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
                if (!INSTALL_RECORD.equals(relative)
                        && !(trusted && SIGNED_ARCHIVE.equals(relative))) actual.add(relative);
                return FileVisitResult.CONTINUE;
            }
        });
        if (!actual.equals(expected.keySet())) throw new IOException("Unexpected package files");

        return new InstalledPackage(id, version, name, publisher, publisherName, entry,
                count, expanded, directory.toFile(), trusted, validatedPackage);
    }

    private void verifyArchiveMatchesRecord(PluginPackageValidator.Result result,
            String id, String version, String name, String publisher, String publisherName,
            String entry, Map<String, Entry> expected, long expanded) throws IOException {
        if (!id.equals(result.getPluginId()) || !version.equals(result.getVersion())
                || !name.equals(result.getName()) || !publisher.equals(result.getPublisherId())
                || !publisherName.equals(result.getPublisherName())
                || !entry.equals(result.getEntryPath()) || result.getFileCount() != expected.size()) {
            throw new IOException("Signed archive identity does not match install record");
        }
        long total = 0;
        for (PluginPackageValidator.FileRecord file : result.getFiles()) {
            Entry record = expected.get(file.getPath());
            if (record == null || record.size != file.getSize()
                    || !record.hash.equals(file.getSha256())) {
                throw new IOException("Signed archive inventory does not match installed payload");
            }
            total += file.getSize();
        }
        if (total != expanded) throw new IOException("Signed archive expanded size mismatch");
    }

    private boolean safePath(String value) {
        if (value == null || !value.startsWith("plugin/") || value.startsWith("/")
                || value.contains("\\") || value.contains(":")) return false;
        String[] parts = value.split("/", -1);
        if (parts.length < 2 || parts.length > 8) return false;
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
            for (char character : part.toCharArray()) {
                if (!(character >= 'a' && character <= 'z')
                        && !(character >= 'A' && character <= 'Z')
                        && !(character >= '0' && character <= '9')
                        && character != '.' && character != '_' && character != '-') return false;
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
            if (!Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(value)) {
                throw new IOException("Non-canonical record encoding");
            }
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (IllegalArgumentException | CharacterCodingException exception) {
            throw new IOException("Bad record encoding", exception);
        }
    }

    private String required(Map<String, String> fields, String key) throws IOException {
        String value = fields.get(key);
        if (value == null) throw new IOException("Missing " + key);
        return value;
    }

    private long number(String value) throws IOException {
        try {
            if (value == null || value.isEmpty() || value.length() > 19
                    || value.length() > 1 && value.charAt(0) == '0') {
                throw new NumberFormatException();
            }
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new IOException("Invalid record number", exception);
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
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest.digest()) {
                result.append(Character.forDigit((value >>> 4) & 15, 16));
                result.append(Character.forDigit(value & 15, 16));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 unavailable", exception);
        }
    }

    private void deleteTree(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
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
        private final boolean enabled = false;
        private final boolean verified;
        private final PluginPackageValidator.Result validatedPackage;

        InstalledPackage(String id, String version, String name, String publisherId,
                String publisherName, String entry, int count, long bytes, File directory,
                boolean verified, PluginPackageValidator.Result validatedPackage) {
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
        public boolean isPublisherVerified() { return verified; }
        public PluginPackageValidator.Result getValidatedPackage() { return validatedPackage; }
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
