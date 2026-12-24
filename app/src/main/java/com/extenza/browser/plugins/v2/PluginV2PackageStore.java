package com.extenza.browser.plugins.v2;

import android.content.Context;
import android.os.Build;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Disabled-only V2 package store. Every install is revalidated and checked
 * against an already trusted publisher key. It never starts plugin code.
 */
public final class PluginV2PackageStore {
    private static final Pattern ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:[.-][a-z0-9]+)+(?:\\.[a-z][a-z0-9_-]*)+$");
    private static final String ARCHIVE_NAME = "package.extplugin";
    private static final String RECORD_NAME = "install-record.json";
    private static final String SELECTED_VERSION_NAME = ".selected-version";
    private static final Object LOCK = new Object();

    private final Context appContext;
    private final File root;
    private final File validationRoot;
    private final PluginArchiveValidator archiveValidator;
    private final PluginSignatureVerifier signatureVerifier;

    public PluginV2PackageStore(Context context, File privateRoot) throws IOException {
        if (context == null || privateRoot == null) {
            throw new IllegalArgumentException("Application context and private root are required.");
        }
        appContext = context.getApplicationContext() == null
                ? context : context.getApplicationContext();
        if (Files.isSymbolicLink(privateRoot.toPath())) throw new IOException("Unsafe V2 package root.");
        if (!privateRoot.exists() && !privateRoot.mkdirs()) {
            throw new IOException("Could not create V2 package root.");
        }
        root = privateRoot.getCanonicalFile();
        if (!root.isDirectory() || !root.canWrite()) throw new IOException("V2 package root is not writable.");
        validationRoot = new File(root, ".validation");
        if (!validationRoot.exists() && !validationRoot.mkdirs()) {
            throw new IOException("Could not create V2 validation directory.");
        }
        archiveValidator = new PluginArchiveValidator();
        signatureVerifier = new PluginSignatureVerifier();
    }

    /**
     * Installs a package disabled. Publisher trust must already have been
     * established by a separate explicit fingerprint-confirmation UI.
     */
    public InstalledPackage installVerified(File archive) throws IOException {
        return installVerified(archive, null);
    }

    /** Installs a verified package while retaining a validated GitHub source for update discovery. */
    public InstalledPackage installVerified(File archive, String sourceUrl) throws IOException {
        final String safeSource;
        if (sourceUrl == null || sourceUrl.trim().isEmpty()) safeSource = "";
        else {
            try { safeSource = PluginSourceLink.parse(sourceUrl.trim()).getUri().toString(); }
            catch (IllegalArgumentException exception) { throw new IOException("Plugin update source is not a supported GitHub URL.", exception); }
        }
        synchronized (LOCK) {
            PluginArchiveValidator.ValidatedArchive validated =
                    archiveValidator.validateAndExtract(archive, validationRoot, 1, Build.VERSION.SDK_INT);
            File incoming = null;
            try {
                PluginManifestValidator.Manifest manifest = validated.getManifest();
                TrustedPublisherKey trusted = PluginPublisherTrustStore.findTrustedPublisher(
                        appContext, manifest.getPublisherId());
                if (trusted == null) throw new IOException("Publisher key is not trusted on this device.");
                PluginSignatureVerifier.VerificationResult verification =
                        signatureVerifier.verify(validated, trusted);
                if (!verification.isVerified()) {
                    throw new IOException("Publisher signature rejected: " + verification.getMessage());
                }
                if (!ID.matcher(manifest.getId()).matches()
                        || !PluginVersion.isValid(manifest.getVersion())) {
                    throw new IOException("Validated package identity is not safe for storage.");
                }

                File pluginDirectory = new File(root, manifest.getId());
                if (Files.isSymbolicLink(pluginDirectory.toPath())) {
                    throw new IOException("Plugin directory is unsafe.");
                }
                if (!pluginDirectory.exists() && !pluginDirectory.mkdir()) {
                    throw new IOException("Could not create plugin identity directory.");
                }
                File destination = new File(pluginDirectory, manifest.getVersion());
                if (destination.exists()) {
                    throw new IOException("This plugin version is already installed; updates never overwrite in place.");
                }

                incoming = new File(pluginDirectory, ".incoming-" + UUID.randomUUID());
                if (!incoming.mkdir()) throw new IOException("Could not create atomic install staging directory.");
                File storedArchive = new File(incoming, ARCHIVE_NAME);
                copyBounded(archive, storedArchive, PluginDownloadService.MAX_PACKAGE_BYTES);
                String archiveHash = sha256(storedArchive);
                JSONObject record = new JSONObject();
                record.put("formatVersion", 1);
                record.put("pluginId", manifest.getId());
                record.put("version", manifest.getVersion());
                record.put("publisherId", manifest.getPublisherId());
                record.put("publisherFingerprint", trusted.getFingerprint());
                record.put("archiveSha256", archiveHash);
                record.put("archiveBytes", storedArchive.length());
                record.put("installedAtEpochMillis", System.currentTimeMillis());
                record.put("sourceUrl", safeSource);
                writeSynced(new File(incoming, RECORD_NAME),
                        record.toString().getBytes(StandardCharsets.UTF_8));
                try {
                    Files.move(incoming.toPath(), destination.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException exception) {
                    throw new IOException("Atomic plugin installation is unavailable on this filesystem.", exception);
                }
                incoming = null;
                selectVersionLocked(manifest.getId(), manifest.getVersion());
                return new InstalledPackage(manifest, trusted.getFingerprint(), archiveHash,
                        destination, true, true,
                        "Publisher signature verified; installed disabled.");
            } catch (JSONException exception) {
                throw new IOException("Could not write V2 install record.", exception);
            } finally {
                validated.discard();
                if (incoming != null && incoming.exists()) deleteTree(incoming.toPath());
            }
        }
    }

    /** Revalidates every stored archive and current publisher trust on every scan. */
    public ScanResult scan() throws IOException {
        synchronized (LOCK) {
            List<InstalledPackage> installed = new ArrayList<>();
            List<String> issues = new ArrayList<>();
            File[] pluginDirectories = root.listFiles();
            if (pluginDirectories == null) throw new IOException("Cannot enumerate V2 package root.");
            for (File pluginDirectory : pluginDirectories) {
                if (pluginDirectory.getName().startsWith(".") || !pluginDirectory.isDirectory()) continue;
                String id = pluginDirectory.getName();
                if (!ID.matcher(id).matches() || Files.isSymbolicLink(pluginDirectory.toPath())) {
                    issues.add("Unsafe V2 plugin directory: " + id);
                    continue;
                }
                File[] versions = pluginDirectory.listFiles();
                if (versions == null) {
                    issues.add(id + ": cannot enumerate versions");
                    continue;
                }
                for (File versionDirectory : versions) {
                    if (versionDirectory.getName().startsWith(".") || !versionDirectory.isDirectory()) continue;
                    try {
                        installed.add(readInstalled(id, versionDirectory));
                    } catch (Exception exception) {
                        issues.add(id + "/" + versionDirectory.getName() + ": "
                                + safeMessage(exception));
                    }
                }
            }
            return new ScanResult(installed, issues);
        }
    }

    private InstalledPackage readInstalled(String id, File versionDirectory) throws IOException {
        if (Files.isSymbolicLink(versionDirectory.toPath())
                || !PluginVersion.isValid(versionDirectory.getName())) {
            throw new IOException("Unsafe or invalid version directory.");
        }
        File recordFile = new File(versionDirectory, RECORD_NAME);
        File archive = new File(versionDirectory, ARCHIVE_NAME);
        if (Files.isSymbolicLink(recordFile.toPath()) || !recordFile.isFile()
                || recordFile.length() < 1 || recordFile.length() > 8192
                || Files.isSymbolicLink(archive.toPath()) || !archive.isFile()
                || archive.length() < 1 || archive.length() > PluginDownloadService.MAX_PACKAGE_BYTES) {
            throw new IOException("Install record or package archive is missing or unsafe.");
        }
        JSONObject record;
        try (InputStream input = new FileInputStream(recordFile)) {
            byte[] bytes = readBounded(input, 8192);
            record = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (JSONException exception) {
            throw new IOException("Install record is malformed.", exception);
        }
        final String recordPublisher;
        final String recordFingerprint;
        final String recordArchiveHash;
        final String recordSourceUrl;
        try {
            if (record.length() != 9 || record.getInt("formatVersion") != 1
                    || !id.equals(record.getString("pluginId"))
                    || !versionDirectory.getName().equals(record.getString("version"))
                    || archive.length() != record.getLong("archiveBytes")) {
                throw new IOException("Install record identity or archive size mismatch.");
            }
            recordPublisher = record.getString("publisherId");
            recordFingerprint = record.getString("publisherFingerprint");
            recordArchiveHash = record.getString("archiveSha256");
            recordSourceUrl = record.getString("sourceUrl");
            if (!recordSourceUrl.isEmpty()) PluginSourceLink.parse(recordSourceUrl);
        } catch (JSONException exception) {
            throw new IOException("Install record fields are invalid.", exception);
        }
        File[] storedFiles = versionDirectory.listFiles();
        if (storedFiles == null || storedFiles.length != 2) {
            throw new IOException("Unexpected files in installed V2 package directory.");
        }
        for (File stored : storedFiles) {
            if (Files.isSymbolicLink(stored.toPath()) || !stored.isFile()
                    || !(RECORD_NAME.equals(stored.getName()) || ARCHIVE_NAME.equals(stored.getName()))) {
                throw new IOException("Unexpected or unsafe installed V2 package file.");
            }
        }
        if (!sha256(archive).equals(recordArchiveHash)) {
            throw new IOException("Install record archive digest mismatch.");
        }
        PluginArchiveValidator.ValidatedArchive validated =
                archiveValidator.validateAndExtract(archive, validationRoot, 1, Build.VERSION.SDK_INT);
        try {
            PluginManifestValidator.Manifest manifest = validated.getManifest();
            String publisherId = recordPublisher;
            String fingerprint = recordFingerprint;
            if (!id.equals(manifest.getId()) || !versionDirectory.getName().equals(manifest.getVersion())
                    || !publisherId.equals(manifest.getPublisherId())
                    || !fingerprint.matches("[0-9a-f]{64}")) {
                throw new IOException("Stored package identity does not match its manifest.");
            }
            TrustedPublisherKey trusted = PluginPublisherTrustStore.findTrustedPublisher(appContext, publisherId);
            boolean verified = false;
            String status;
            if (trusted == null) {
                status = "Publisher trust is missing or revoked; package quarantined.";
            } else if (!trusted.getFingerprint().equals(fingerprint)) {
                status = "Publisher key fingerprint changed; package quarantined.";
            } else {
                PluginSignatureVerifier.VerificationResult verification =
                        signatureVerifier.verify(validated, trusted);
                verified = verification.isVerified();
                status = verified ? "Publisher signature verified; installed disabled."
                        : "Publisher signature invalid; package quarantined: " + verification.getMessage();
            }
            boolean selected = isSelectedVersion(id, versionDirectory.getName());
            return new InstalledPackage(manifest, fingerprint, recordArchiveHash,
                    versionDirectory, verified, selected, status);
        } finally {
            validated.discard();
        }
    }

    /**
     * Selects a previously installed, currently trusted version as the rollback
     * target. This only changes the package version pin: every package remains
     * disabled and no plugin code is started.
     */
    public void selectVersion(String pluginId, String version) throws IOException {
        if (pluginId == null || version == null || !ID.matcher(pluginId).matches()
                || !PluginVersion.isValid(version)) {
            throw new IOException("Invalid plugin identity.");
        }
        synchronized (LOCK) {
            File pluginDirectory = new File(root, pluginId);
            File versionDirectory = new File(pluginDirectory, version);
            if (Files.isSymbolicLink(pluginDirectory.toPath())
                    || Files.isSymbolicLink(versionDirectory.toPath())
                    || !versionDirectory.isDirectory()) {
                throw new IOException("Rollback target is missing or unsafe.");
            }
            InstalledPackage candidate = readInstalled(pluginId, versionDirectory);
            if (!candidate.isPublisherVerified()) {
                throw new IOException("Rollback target is not trusted; refusing to select it.");
            }
            selectVersionLocked(pluginId, version);
        }
    }

    private void selectVersionLocked(String pluginId, String version) throws IOException {
        File pluginDirectory = new File(root, pluginId);
        File temporary = new File(pluginDirectory, ".selected-" + UUID.randomUUID());
        File selected = new File(pluginDirectory, SELECTED_VERSION_NAME);
        try {
            writeSynced(temporary, version.getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(temporary.toPath(), selected.toPath(),
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic version selection is unavailable.", exception);
            }
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    private boolean isSelectedVersion(String pluginId, String version) throws IOException {
        File selected = new File(new File(root, pluginId), SELECTED_VERSION_NAME);
        if (!selected.exists()) return false;
        if (Files.isSymbolicLink(selected.toPath()) || !selected.isFile() || selected.length() > 128) {
            throw new IOException("Selected-version marker is unsafe.");
        }
        byte[] bytes;
        try (InputStream input = new FileInputStream(selected)) {
            bytes = readBounded(input, 128);
        }
        String selectedVersion = new String(bytes, StandardCharsets.UTF_8).trim();
        if (!PluginVersion.isValid(selectedVersion)) {
            throw new IOException("Selected-version marker is malformed.");
        }
        return version.equals(selectedVersion);
    }

    /** Removes one exact version directory; callers must obtain user confirmation first. */
    public void uninstall(String pluginId, String version) throws IOException {
        if (pluginId == null || version == null || !ID.matcher(pluginId).matches()
                || !PluginVersion.isValid(version)) {
            throw new IOException("Invalid plugin identity.");
        }
        synchronized (LOCK) {
            File pluginDirectory = new File(root, pluginId);
            File versionDirectory = new File(pluginDirectory, version);
            if (Files.isSymbolicLink(pluginDirectory.toPath())
                    || Files.isSymbolicLink(versionDirectory.toPath())
                    || !versionDirectory.isDirectory()) {
                throw new IOException("Installed package directory is missing or unsafe.");
            }
            File tombstone = new File(pluginDirectory, ".removing-" + UUID.randomUUID());
            try {
                Files.move(versionDirectory.toPath(), tombstone.toPath(),
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic package removal is unavailable.", exception);
            }
            deleteTree(tombstone.toPath());
            File[] remaining = pluginDirectory.listFiles();
            if (remaining != null && remaining.length == 0) pluginDirectory.delete();
        }
    }

    private static void copyBounded(File source, File destination, long maxBytes) throws IOException {
        if (source == null || !source.isFile() || source.length() < 1 || source.length() > maxBytes) {
            throw new IOException("Source package is missing or exceeds the size limit.");
        }
        try (InputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(destination, false)) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) throw new IOException("Package exceeds the size limit.");
                output.write(buffer, 0, read);
            }
            output.flush();
            output.getFD().sync();
        }
    }

    private static void writeSynced(File target, byte[] bytes) throws IOException {
        try (FileOutputStream output = new FileOutputStream(target, false)) {
            output.write(bytes);
            output.flush();
            output.getFD().sync();
        }
    }

    private static byte[] readBounded(InputStream input, int max) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > max) throw new IOException("Install record exceeds its size limit.");
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = new FileInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            }
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 is unavailable.", exception);
        }
    }

    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return;
        Files.walkFileTree(path, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path directory,
                    BasicFileAttributes attributes) throws IOException {
                if (attributes.isSymbolicLink()) throw new IOException("Symlink in package cleanup tree.");
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file,
                    BasicFileAttributes attributes) throws IOException {
                if (attributes.isSymbolicLink() || !attributes.isRegularFile()) {
                    throw new IOException("Unsafe entry in package cleanup tree.");
                }
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult postVisitDirectory(Path directory,
                    IOException exception) throws IOException {
                if (exception != null) throw exception;
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.trim().isEmpty()) return exception.getClass().getSimpleName();
        return message.length() > 160 ? message.substring(0, 160) : message;
    }

    public static final class InstalledPackage {
        private final PluginManifestValidator.Manifest manifest;
        private final String publisherFingerprint;
        private final String archiveSha256;
        private final File directory;
        private final boolean publisherVerified;
        private final boolean selectedForRollback;
        private final String status;

        InstalledPackage(PluginManifestValidator.Manifest manifest, String publisherFingerprint,
                String archiveSha256, File directory, boolean publisherVerified,
                boolean selectedForRollback, String status) {
            this.manifest = manifest;
            this.publisherFingerprint = publisherFingerprint;
            this.archiveSha256 = archiveSha256;
            this.directory = directory;
            this.publisherVerified = publisherVerified;
            this.selectedForRollback = selectedForRollback;
            this.status = status;
            this.sourceUrl = sourceUrl == null ? "" : sourceUrl;
        }
        public String getSourceUrl() { return sourceUrl; }
        public PluginManifestValidator.Manifest getManifest() { return manifest; }
        public String getPublisherFingerprint() { return publisherFingerprint; }
        public String getArchiveSha256() { return archiveSha256; }
        public File getDirectory() { return directory; }
        public boolean isPublisherVerified() { return publisherVerified; }
        public boolean isSelectedForRollback() { return selectedForRollback; }
        public boolean isEnabled() { return false; }
        public String getStatus() { return status; }
    }

    public static final class ScanResult {
        private final List<InstalledPackage> installed;
        private final List<String> issues;
        ScanResult(List<InstalledPackage> installed, List<String> issues) {
            this.installed = Collections.unmodifiableList(new ArrayList<>(installed));
            this.issues = Collections.unmodifiableList(new ArrayList<>(issues));
        }
        public List<InstalledPackage> getInstalled() { return installed; }
        public List<String> getIssues() { return issues; }
    }
}
