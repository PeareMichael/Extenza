package com.extenza.browser.plugins;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Immutable app-private package store. Installation is atomic and never
 * enables or executes a plugin. Signed installs require trusted signatures;
 * unsigned installs use the separate personal-use admission method. Replacement
 * and updates remain disabled until rollback/update-consent policy is complete.
 */
public final class PluginPackageStore {
    private static final Object LOCK = new Object();
    private static final AtomicLong IDS = new AtomicLong();
    private static final int BUFFER = 8192;
    private final File root;
    private final PluginPackageValidator validator;

    public PluginPackageStore(File privateRoot, PluginPackageValidator validator)
            throws IOException {
        if (privateRoot == null || validator == null) {
            throw new IllegalArgumentException("Private root and validator are required");
        }
        if (!privateRoot.exists() && !privateRoot.mkdirs()) {
            throw new IOException("Could not create plugin storage");
        }
        if (!privateRoot.isDirectory() || Files.isSymbolicLink(privateRoot.toPath())) {
            throw new IOException("Plugin storage root must be a real private directory");
        }
        this.root = privateRoot.getCanonicalFile();
        this.validator = validator;
    }

    public InstalledPlugin install(File source) throws IOException,
            PluginPackageValidator.ValidationException {
        return installInternal(source, null, false, false);
    }

    /**
     * Installs only packages signed by a currently active, locally enrolled
     * publisher key. This admission gate does not enable or execute the plugin.
     */
    public InstalledPlugin installTrusted(File source, PluginPackageSignatureVerifier verifier)
            throws IOException, PluginPackageValidator.ValidationException {
        if (verifier == null) throw new IllegalArgumentException("Signature verifier is required");
        return installInternal(source, verifier, true, false);
    }

    /** Installs an unsigned package under the explicit personal-use confirmation flow. */
    public InstalledPlugin installPersonalUse(File source, PluginPackageSignatureVerifier verifier)
            throws IOException, PluginPackageValidator.ValidationException {
        if (verifier == null) throw new IllegalArgumentException("Package verifier is required");
        return installInternal(source, verifier, true, true);
    }

    private InstalledPlugin installInternal(File source, PluginPackageSignatureVerifier verifier,
                                             boolean requireTrustedSignature,
                                             boolean allowUnsignedPersonalUse) throws IOException,
            PluginPackageValidator.ValidationException {
        if (source == null || !source.isFile() || Files.isSymbolicLink(source.toPath())) {
            throw new IOException("A regular package archive is required");
        }
        synchronized (LOCK) {
            File archive = new File(root, ".incoming-" + IDS.incrementAndGet());
            File staging = null;
            try {
                copyBounded(source, archive, PluginPackageValidator.MAX_ARCHIVE_BYTES);
                final PluginPackageValidator.Result result;
                try (InputStream input = new BufferedInputStream(new FileInputStream(archive))) {
                    result = validator.validate(input);
                }
                if (requireTrustedSignature) {
                    PluginPackageSignatureVerifier.Result signature = verifier.verify(result);
                    boolean accepted = allowUnsignedPersonalUse
                            ? signature.isAcceptedForPersonalUse() : signature.isVerified();
                    if (!accepted) {
                        throw new IOException("Package acceptance failed: "
                                + signature.getStatus().name());
                    }
                }

                File pluginRoot = new File(root, result.getPluginId());
                if (pluginRoot.exists()) {
                    throw new IOException("Plugin ID is already installed; replacement is disabled");
                }
                staging = new File(root, ".staging-" + IDS.incrementAndGet());
                if (!staging.mkdir()) throw new IOException("Could not create staging directory");

                extractVerified(archive, staging, result);
                if (requireTrustedSignature) {
                    copyBounded(archive, new File(staging, ".extenza-signed-package"),
                            PluginPackageValidator.MAX_ARCHIVE_BYTES);
                }
                writeRecord(staging, result, requireTrustedSignature);

                File destination = new File(pluginRoot, result.getVersion());
                if (!pluginRoot.mkdir()) throw new IOException("Could not create plugin registry directory");
                try {
                    Files.move(staging.toPath(), destination.toPath(),
                            StandardCopyOption.ATOMIC_MOVE);
                    staging = null;
                } catch (AtomicMoveNotSupportedException exception) {
                    deleteTree(pluginRoot);
                    throw new IOException("Atomic installation unavailable; package not installed", exception);
                } catch (IOException exception) {
                    deleteTree(pluginRoot);
                    throw exception;
                }
                lockDown(destination);
                return new InstalledPlugin(result, destination, requireTrustedSignature);
            } finally {
                if (staging != null) deleteTree(staging);
                if (archive.exists() && !archive.delete()) archive.deleteOnExit();
            }
        }
    }

    private void copyBounded(File source, File target, long maximum) throws IOException {
        long count = 0;
        byte[] buffer = new byte[BUFFER];
        try (InputStream in = new BufferedInputStream(new FileInputStream(source));
             FileOutputStream raw = new FileOutputStream(target, false);
             BufferedOutputStream out = new BufferedOutputStream(raw)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                count += read;
                if (count > maximum) throw new IOException("Compressed package exceeds size limit");
                out.write(buffer, 0, read);
            }
            out.flush();
            raw.getFD().sync();
        } catch (IOException exception) {
            target.delete();
            throw exception;
        }
        if (count == 0) throw new IOException("Package archive is empty");
    }

    private void extractVerified(File archive, File staging,
                                 PluginPackageValidator.Result result) throws IOException {
        Map<String, PluginPackageValidator.FileRecord> expected = new HashMap<>();
        for (PluginPackageValidator.FileRecord file : result.getFiles()) {
            expected.put(file.getPath(), file);
        }
        Map<String, Boolean> done = new HashMap<>();
        byte[] buffer = new byte[BUFFER];
        String stagingPath = staging.getCanonicalPath() + File.separator;

        try (ZipInputStream zip = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) throw new IOException("Directory entries are not supported");
                if ("manifest.json".equals(entry.getName())) {
                    drain(zip, buffer);
                    zip.closeEntry();
                    continue;
                }
                PluginPackageValidator.FileRecord record = expected.get(entry.getName());
                if (record == null || done.containsKey(entry.getName())) {
                    throw new IOException("Package changed after validation");
                }
                File output = new File(staging, entry.getName());
                if (!output.getCanonicalPath().startsWith(stagingPath)) {
                    throw new IOException("Package path escaped staging directory");
                }
                File parent = output.getParentFile();
                if (!parent.exists() && !parent.mkdirs()) {
                    throw new IOException("Could not create package directory");
                }
                if (Files.isSymbolicLink(parent.toPath())
                        || !parent.getCanonicalPath().startsWith(stagingPath)) {
                    throw new IOException("Unsafe package directory");
                }

                MessageDigest digest = sha256();
                long size = 0;
                try (FileOutputStream raw = new FileOutputStream(output, false);
                     BufferedOutputStream out = new BufferedOutputStream(raw)) {
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        size += read;
                        if (size > PluginPackageValidator.MAX_FILE_BYTES) {
                            throw new IOException("Expanded file exceeds size limit");
                        }
                        digest.update(buffer, 0, read);
                        out.write(buffer, 0, read);
                    }
                    out.flush();
                    raw.getFD().sync();
                }
                if (size != record.getSize()
                        || !hex(digest.digest()).equals(record.getSha256())) {
                    throw new IOException("Extracted file failed integrity verification");
                }
                done.put(entry.getName(), Boolean.TRUE);
                zip.closeEntry();
            }
        }
        if (done.size() != expected.size()
                || !new File(staging, result.getEntryPath()).isFile()) {
            throw new IOException("Installed package inventory is incomplete");
        }
    }

    private void writeRecord(File staging, PluginPackageValidator.Result result,
                              boolean publisherVerified) throws IOException {
        StringBuilder record = new StringBuilder(publisherVerified ? "format=3\n" : "format=2\n")
                .append("id=").append(result.getPluginId()).append('\n')
                .append("version=").append(result.getVersion()).append('\n')
                .append("publisherId=").append(result.getPublisherId()).append('\n')
                .append("name64=").append(encodeRecordValue(result.getName())).append('\n')
                .append("publisherName64=").append(encodeRecordValue(result.getPublisherName())).append('\n')
                .append("entry64=").append(encodeRecordValue(result.getEntryPath())).append('\n')
                .append("expandedBytes=").append(payloadExpandedBytes(result)).append('\n')
                .append("fileCount=").append(result.getFiles().size()).append('\n')
                .append("publisherVerified=").append(publisherVerified).append('\n')
                .append("enabled=false\n");
        if (publisherVerified) {
            File signedArchive = new File(staging, ".extenza-signed-package");
            record.append("archiveBytes=").append(signedArchive.length()).append('\n')
                    .append("archiveSha256=").append(sha256File(signedArchive)).append('\n')
                    .append("publisherFingerprint=").append(result.getPublisherKeyFingerprint()).append('\n');
        }
        int index = 0;
        for (PluginPackageValidator.FileRecord item : result.getFiles()) {
            record.append("file.").append(index++).append('=')
                    .append(encodeRecordValue(item.getPath())).append('|')
                    .append(item.getSize()).append('|').append(item.getSha256()).append('\n');
        }
        File file = new File(staging, ".extenza-install-record");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(record.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        }
    }

    private long payloadExpandedBytes(PluginPackageValidator.Result result) {
        long total = 0;
        for (PluginPackageValidator.FileRecord item : result.getFiles()) total += item.getSize();
        return total;
    }

    private String encodeRecordValue(String value) {
        return java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void drain(InputStream input, byte[] buffer) throws IOException {
        while (input.read(buffer) != -1) { /* already validated from staged archive */ }
    }

    private String sha256File(File file) throws IOException {
        MessageDigest digest = sha256();
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buffer = new byte[BUFFER];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        return hex(digest.digest());
    }

    private MessageDigest sha256() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 unavailable", exception);
        }
    }

    private String hex(byte[] bytes) { return toHex(bytes); }
    private static String toHex(byte[] bytes) {
        StringBuilder value = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            value.append(Character.forDigit((b >>> 4) & 15, 16));
            value.append(Character.forDigit(b & 15, 16));
        }
        return value.toString();
    }

    private void lockDown(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) lockDown(child);
        file.setWritable(false, true);
        file.setReadable(true, true);
        if (file.isDirectory()) file.setExecutable(true, true);
    }

    private void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        file.setWritable(true, true);
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }

    public static final class InstalledPlugin {
        private final PluginPackageValidator.Result result;
        private final File directory;
        private final boolean publisherVerified;
        InstalledPlugin(PluginPackageValidator.Result result, File directory,
                        boolean publisherVerified) {
            this.result = result;
            this.directory = directory;
            this.publisherVerified = publisherVerified;
        }
        public String getId() { return result.getPluginId(); }
        public String getVersion() { return result.getVersion(); }
        public String getName() { return result.getName(); }
        public String getPublisherId() { return result.getPublisherId(); }
        public String getPublisherName() { return result.getPublisherName(); }
        public int getFileCount() { return result.getFileCount(); }
        public long getExpandedBytes() { return result.getExpandedBytes(); }
        public File getDirectory() { return directory; }
        public boolean isEnabled() { return false; }
        public boolean isPublisherVerified() {
            return publisherVerified && result.hasSignature();
        }
        public boolean isPackageAccepted() { return publisherVerified; }
        public PluginPackageValidator.Result getValidatedPackage() { return result; }
    }
}
