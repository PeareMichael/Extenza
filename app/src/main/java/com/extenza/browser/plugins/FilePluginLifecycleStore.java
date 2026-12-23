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
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * App-private, HMAC-authenticated plugin enablement state. Only explicitly
 * enabled plugin versions are stored; missing or corrupt state means disabled.
 */
public final class FilePluginLifecycleStore implements PluginLifecycleStore {
    private static final Object JVM_LOCK = new Object();
    private static final String STORE_NAME = "plugin-lifecycle.dat";
    private static final String LOCK_NAME = "plugin-lifecycle.lock";
    private static final int MAX_STORE_BYTES = 128 * 1024;
    private static final int MAX_RECORDS = 512;
    private static final Pattern ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern VERSION = Pattern.compile(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");

    private final Path directory;
    private final Path storePath;
    private final Path lockPath;
    private final PluginGrantIntegrity integrity;

    public FilePluginLifecycleStore(File appPrivateDirectory,
                                    PluginGrantIntegrity integrity) throws IOException {
        if (appPrivateDirectory == null || integrity == null) {
            throw new IllegalArgumentException("Private directory and integrity are required");
        }
        Path requested = appPrivateDirectory.toPath();
        if (Files.isSymbolicLink(requested)) throw new IOException("Lifecycle directory is a symlink");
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

    @Override public boolean isEnabled(String pluginId, String pluginVersion) throws IOException {
        validateIdentity(pluginId, pluginVersion);
        return withLock(() -> load().containsKey(recordId(pluginId, pluginVersion)));
    }

    @Override public void setEnabled(String pluginId, String pluginVersion, boolean enabled,
                                     long updatedAtEpochMillis) throws IOException {
        validateIdentity(pluginId, pluginVersion);
        if (updatedAtEpochMillis <= 0) throw new IOException("Lifecycle timestamp is invalid");
        withLock(() -> {
            Map<String, Long> records = load();
            String id = recordId(pluginId, pluginVersion);
            if (enabled) records.put(id, updatedAtEpochMillis);
            else records.remove(id);
            write(records);
            return null;
        });
    }

    @Override public void removeAllForPlugin(String pluginId) throws IOException {
        validatePluginId(pluginId);
        withLock(() -> {
            Map<String, Long> records = load();
            String prefix = pluginId + "|";
            boolean changed = records.keySet().removeIf(key -> key.startsWith(prefix));
            if (changed) write(records);
            return null;
        });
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

    private Map<String, Long> load() throws IOException {
        Map<String, Long> records = new TreeMap<>();
        if (!Files.exists(storePath, LinkOption.NOFOLLOW_LINKS)) return records;
        if (Files.isSymbolicLink(storePath) || !Files.isRegularFile(storePath)) {
            throw new IOException("Lifecycle store path is unsafe");
        }
        long length = Files.size(storePath);
        if (length < 1 || length > MAX_STORE_BYTES) {
            throw new IOException("Lifecycle store size is invalid");
        }
        String envelope = decodeUtf8(Files.readAllBytes(storePath));
        String[] lines = envelope.split("\\n", -1);
        if (lines.length != 4 || !"EXTENZA-PLUGIN-LIFECYCLE-ENVELOPE-1".equals(lines[0])
                || !lines[1].startsWith("payload=") || !lines[2].startsWith("mac=")
                || !lines[3].isEmpty()) {
            throw new IOException("Lifecycle envelope is malformed");
        }
        byte[] payload = decode64(lines[1].substring(8));
        byte[] tag = decode64(lines[2].substring(4));
        if (payload.length < 1 || payload.length > MAX_STORE_BYTES || tag.length != 32
                || !integrity.verify(payload, tag)) {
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
            if (fields.length != 3) throw new IOException("Lifecycle record is malformed");
            validateIdentity(fields[0], fields[1]);
            String id = recordId(fields[0], fields[1]);
            if (id.compareTo(previous) <= 0) {
                throw new IOException("Lifecycle records are not sorted and unique");
            }
            previous = id;
            long updated = parseTimestamp(fields[2]);
            records.put(id, updated);
        }
        return records;
    }

    private void write(Map<String, Long> records) throws IOException {
        if (records.size() > MAX_RECORDS) throw new IOException("Lifecycle record limit exceeded");
        StringBuilder body = new StringBuilder("EXTENZA-PLUGIN-LIFECYCLE-V1\\n");
        for (Map.Entry<String, Long> entry : new TreeMap<>(records).entrySet()) {
            String[] identity = entry.getKey().split("\\|", -1);
            if (identity.length != 2) throw new IOException("Lifecycle identity is malformed");
            validateIdentity(identity[0], identity[1]);
            if (entry.getValue() == null || entry.getValue() <= 0) {
                throw new IOException("Lifecycle timestamp is invalid");
            }
            body.append(identity[0]).append('|').append(identity[1]).append('|')
                    .append(entry.getValue()).append('\\n');
        }
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        byte[] tag = integrity.sign(payload);
        if (tag == null || tag.length != 32) {
            throw new IOException("Lifecycle authenticator returned an invalid tag");
        }
        String envelope = "EXTENZA-PLUGIN-LIFECYCLE-ENVELOPE-1\\npayload="
                + encode64(payload) + "\\nmac=" + encode64(tag) + "\\n";
        byte[] bytes = envelope.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STORE_BYTES) throw new IOException("Lifecycle store size limit exceeded");
        Path temporary = directory.resolve(".plugin-lifecycle-" + UUID.randomUUID() + ".tmp");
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
                throw new IOException("Atomic lifecycle store replacement is unavailable", exception);
            }
            restrict(storePath.toFile());
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private String decodeUtf8(byte[] bytes) throws IOException {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Lifecycle store encoding is invalid", exception);
        }
    }

    private String encode64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private byte[] decode64(String value) throws IOException {
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(value);
            if (!encode64(bytes).equals(value)) throw new IOException("Non-canonical base64url");
            return bytes;
        } catch (IllegalArgumentException exception) {
            throw new IOException("Lifecycle base64url is invalid", exception);
        }
    }

    private long parseTimestamp(String value) throws IOException {
        try {
            if (value.isEmpty() || value.length() > 19
                    || (value.length() > 1 && value.charAt(0) == '0')) {
                throw new NumberFormatException();
            }
            long timestamp = Long.parseLong(value);
            if (timestamp <= 0) throw new NumberFormatException();
            return timestamp;
        } catch (NumberFormatException exception) {
            throw new IOException("Lifecycle timestamp is invalid");
        }
    }

    private void validatePluginId(String value) throws IOException {
        if (value == null || !ID.matcher(value).matches()) {
            throw new IOException("Plugin ID is invalid");
        }
    }

    private void validateIdentity(String pluginId, String version) throws IOException {
        validatePluginId(pluginId);
        if (version == null || !VERSION.matcher(version).matches()) {
            throw new IOException("Plugin version is invalid");
        }
    }

    private String recordId(String pluginId, String version) {
        return pluginId + "|" + version;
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
