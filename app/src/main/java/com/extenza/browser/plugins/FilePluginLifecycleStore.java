package com.extenza.browser.plugins;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/** HMAC-authenticated, atomic plugin enable/disable state. */
public final class FilePluginLifecycleStore implements PluginLifecycleStore {
    private static final Object JVM_LOCK = new Object();
    private static final String STORE_NAME = "plugin-lifecycle.dat";
    private static final String LOCK_NAME = "plugin-lifecycle.lock";
    private static final int MAX_STORE_BYTES = 256 * 1024;
    private static final int MAX_RECORDS = 256;
    private static final Pattern ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern VERSION = Pattern.compile(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");
    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");

    private final Path directory;
    private final Path storePath;
    private final Path lockPath;
    private final PluginGrantIntegrity integrity;

    public FilePluginLifecycleStore(File appPrivateDirectory,
                                    PluginGrantIntegrity integrity) throws IOException {
        if (appPrivateDirectory == null || integrity == null) {
            throw new IllegalArgumentException("Private directory and integrity provider are required");
        }
        if (Files.isSymbolicLink(appPrivateDirectory.toPath())) {
            throw new IOException("Lifecycle directory is a symlink");
        }
        File canonical = appPrivateDirectory.getCanonicalFile();
        if (!canonical.exists() && !canonical.mkdirs()) {
            throw new IOException("Cannot create lifecycle directory");
        }
        if (!canonical.isDirectory()) throw new IOException("Lifecycle path is not a directory");
        directory = canonical.toPath();
        storePath = directory.resolve(STORE_NAME);
        lockPath = directory.resolve(LOCK_NAME);
        this.integrity = integrity;
        restrict(directory.toFile());
    }

    @Override public LifecycleRecord find(String pluginId, String pluginVersion,
            String publisherFingerprint, String archiveSha256) throws IOException {
        validateIdentity(pluginId, pluginVersion, publisherFingerprint, archiveSha256);
        return withLock(() -> {
            LifecycleRecord record = load().get(key(pluginId, pluginVersion));
            if (record == null
                    || !publisherFingerprint.equals(record.getPublisherFingerprint())
                    || !archiveSha256.equals(record.getArchiveSha256())) return null;
            return record;
        });
    }

    @Override public void setEnabled(String pluginId, String pluginVersion,
            String publisherFingerprint, String archiveSha256,
            boolean enabled, long changedAtEpochMillis) throws IOException {
        validateIdentity(pluginId, pluginVersion, publisherFingerprint, archiveSha256);
        if (changedAtEpochMillis < 0) throw new IOException("Lifecycle timestamp is invalid");
        withLock(() -> {
            Map<String, LifecycleRecord> records = load();
            String key = key(pluginId, pluginVersion);
            LifecycleRecord previous = records.get(key);
            if (previous != null && changedAtEpochMillis < previous.getChangedAtEpochMillis()) {
                throw new IOException("Lifecycle timestamp moved backwards");
            }
            records.put(key, new LifecycleRecord(pluginId, pluginVersion,
                    publisherFingerprint, archiveSha256, enabled, changedAtEpochMillis));
            if (records.size() > MAX_RECORDS) throw new IOException("Lifecycle record limit exceeded");
            write(records);
            return null;
        });
    }

    @Override public void remove(String pluginId, String pluginVersion) throws IOException {
        validateIdAndVersion(pluginId, pluginVersion);
        withLock(() -> {
            Map<String, LifecycleRecord> records = load();
            if (records.remove(key(pluginId, pluginVersion)) != null) write(records);
            return null;
        });
    }

    @Override public void disableAllForPublisher(String publisherFingerprint,
                                                   long changedAtEpochMillis) throws IOException {
        if (publisherFingerprint == null || !HASH.matcher(publisherFingerprint).matches()
                || changedAtEpochMillis <= 0) {
            throw new IOException("Publisher lifecycle identity or timestamp is invalid");
        }
        withLock(() -> {
            Map<String, LifecycleRecord> records = load();
            boolean changed = false;
            for (Map.Entry<String, LifecycleRecord> entry
                    : new java.util.ArrayList<>(records.entrySet())) {
                LifecycleRecord record = entry.getValue();
                if (publisherFingerprint.equals(record.getPublisherFingerprint())
                        && record.isEnabled()) {
                    if (changedAtEpochMillis < record.getChangedAtEpochMillis()) {
                        throw new IOException("Lifecycle timestamp cannot move backwards");
                    }
                    records.put(entry.getKey(), new LifecycleRecord(record.getPluginId(),
                            record.getPluginVersion(), record.getPublisherFingerprint(),
                            record.getArchiveSha256(), false, changedAtEpochMillis));
                    changed = true;
                }
            }
            if (changed) write(records);
            return null;
        });
    }

    @Override public void removeAllForPlugin(String pluginId) throws IOException {
        if (pluginId == null || !ID.matcher(pluginId).matches()) {
            throw new IOException("Plugin ID is invalid");
        }
        withLock(() -> {
            Map<String, LifecycleRecord> records = load();
            boolean changed = records.entrySet().removeIf(
                    entry -> pluginId.equals(entry.getValue().getPluginId()));
            if (changed) write(records);
            return null;
        });
    }

    private Map<String, LifecycleRecord> load() throws IOException {
        Map<String, LifecycleRecord> records = new TreeMap<>();
        if (!Files.exists(storePath)) return records;
        if (Files.isSymbolicLink(storePath) || !Files.isRegularFile(storePath)) {
            throw new IOException("Lifecycle store path is unsafe");
        }
        long size = Files.size(storePath);
        if (size < 1 || size > MAX_STORE_BYTES) throw new IOException("Lifecycle store size is invalid");
        String envelope = decodeUtf8(Files.readAllBytes(storePath));
        String[] lines = envelope.split("\\n", -1);
        if (lines.length != 4 || !"EXTENZA-PLUGIN-LIFECYCLE-ENVELOPE-1".equals(lines[0])
                || !lines[1].startsWith("payload=") || !lines[2].startsWith("mac=")
                || !lines[3].isEmpty()) throw new IOException("Lifecycle envelope is malformed");
        byte[] payload = decode64(lines[1].substring(8));
        byte[] mac = decode64(lines[2].substring(4));
        if (payload.length < 1 || payload.length > MAX_STORE_BYTES || mac.length != 32
                || !integrity.verify(payload, mac)) {
            throw new IOException("Lifecycle store authentication failed");
        }
        String body = decodeUtf8(payload);
        String[] rows = body.split("\\n", -1);
        if (rows.length < 2 || !"EXTENZA-PLUGIN-LIFECYCLE-V1".equals(rows[0])
                || !rows[rows.length - 1].isEmpty() || rows.length - 2 > MAX_RECORDS) {
            throw new IOException("Lifecycle payload is malformed");
        }
        String previous = "";
        for (int index = 1; index < rows.length - 1; index++) {
            String[] fields = rows[index].split("\\|", -1);
            if (fields.length != 6) throw new IOException("Lifecycle record is malformed");
            String pluginId = fields[0], version = fields[1];
            String publisherFingerprint = fields[2], archiveSha256 = fields[3];
            validateIdentity(pluginId, version, publisherFingerprint, archiveSha256);
            String recordKey = key(pluginId, version);
            if (recordKey.compareTo(previous) <= 0) {
                throw new IOException("Lifecycle records are not sorted and unique");
            }
            previous = recordKey;
            if (!"true".equals(fields[4]) && !"false".equals(fields[4])) {
                throw new IOException("Lifecycle enabled state is invalid");
            }
            long changedAt = parseLong(fields[5]);
            records.put(recordKey, new LifecycleRecord(pluginId, version,
                    publisherFingerprint, archiveSha256, Boolean.parseBoolean(fields[4]), changedAt));
        }
        return records;
    }

    private void write(Map<String, LifecycleRecord> records) throws IOException {
        if (records.size() > MAX_RECORDS) throw new IOException("Lifecycle record limit exceeded");
        StringBuilder body = new StringBuilder("EXTENZA-PLUGIN-LIFECYCLE-V1\n");
        for (LifecycleRecord record : new TreeMap<>(records).values()) {
            body.append(record.getPluginId()).append('|')
                    .append(record.getPluginVersion()).append('|')
                    .append(record.getPublisherFingerprint()).append('|')
                    .append(record.getArchiveSha256()).append('|')
                    .append(record.isEnabled()).append('|')
                    .append(record.getChangedAtEpochMillis()).append('\n');
        }
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        byte[] mac = integrity.sign(payload);
        if (mac == null || mac.length != 32) throw new IOException("Lifecycle authenticator returned invalid MAC");
        String envelope = "EXTENZA-PLUGIN-LIFECYCLE-ENVELOPE-1\npayload="
                + encode64(payload) + "\nmac=" + encode64(mac) + "\n";
        byte[] bytes = envelope.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STORE_BYTES) throw new IOException("Lifecycle store size limit exceeded");
        Path temporary = directory.resolve(".lifecycle-" + UUID.randomUUID() + ".tmp");
        try {
            try (FileOutputStream output = new FileOutputStream(temporary.toFile())) {
                restrict(temporary.toFile());
                output.write(bytes);
                output.getFD().sync();
            }
            try {
                Files.move(temporary, storePath, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic lifecycle store replacement unavailable", exception);
            }
            restrict(storePath.toFile());
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private <T> T withLock(IoOperation<T> operation) throws IOException {
        synchronized (JVM_LOCK) {
            if (Files.isSymbolicLink(lockPath)) throw new IOException("Lifecycle lock path is unsafe");
            try (FileChannel channel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                restrict(lockPath.toFile());
                return operation.run();
            }
        }
    }

    private void validateIdentity(String id, String version, String fingerprint, String archiveHash)
            throws IOException {
        validateIdAndVersion(id, version);
        if (fingerprint == null || !HASH.matcher(fingerprint).matches()
                || archiveHash == null || !HASH.matcher(archiveHash).matches()) {
            throw new IOException("Lifecycle package identity hash is invalid");
        }
    }

    private void validateIdAndVersion(String id, String version) throws IOException {
        if (id == null || !ID.matcher(id).matches()
                || version == null || !VERSION.matcher(version).matches()) {
            throw new IOException("Lifecycle package identity is invalid");
        }
    }

    private String key(String id, String version) { return id + "|" + version; }

    private long parseLong(String value) throws IOException {
        try {
            if (value.isEmpty() || value.length() > 19
                    || value.length() > 1 && value.charAt(0) == '0') throw new NumberFormatException();
            long parsed = Long.parseLong(value);
            if (parsed < 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException exception) {
            throw new IOException("Lifecycle timestamp is invalid");
        }
    }

    private String encode64(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private byte[] decode64(String value) throws IOException {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(value);
            if (!encode64(decoded).equals(value)) throw new IOException("Non-canonical base64url");
            return decoded;
        } catch (IllegalArgumentException exception) {
            throw new IOException("Lifecycle base64url is invalid");
        }
    }

    private String decodeUtf8(byte[] value) throws IOException {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(value)).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Lifecycle UTF-8 encoding is invalid");
        }
    }

    private void restrict(File file) {
        file.setReadable(false, false);
        file.setWritable(false, false);
        file.setExecutable(false, false);
        file.setReadable(true, true);
        file.setWritable(true, true);
        if (file.isDirectory()) file.setExecutable(true, true);
    }

    private interface IoOperation<T> { T run() throws IOException; }
}
