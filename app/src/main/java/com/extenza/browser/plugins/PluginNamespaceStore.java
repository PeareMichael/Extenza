package com.extenza.browser.plugins;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Integrity-protected, per-plugin key/value storage. Plugin identity is always
 * supplied by the host-created session, never by a plugin payload.
 */
public final class PluginNamespaceStore {
    private static final Object LOCK = new Object();
    private static final int MAGIC = 0x4558504E; // EXPN
    private static final int FORMAT = 1;
    private static final int MAX_ENTRIES = 128;
    private static final int MAX_KEY_BYTES = 64;
    private static final int MAX_VALUE_BYTES = 8192;
    private static final int MAX_STORE_BYTES = 1024 * 1024;
    private static final Pattern PLUGIN_ID =
            Pattern.compile("^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    private final File root;
    private final PluginGrantIntegrity integrity;

    public PluginNamespaceStore(File privateRoot, PluginGrantIntegrity integrity)
            throws IOException {
        if (privateRoot == null || integrity == null) {
            throw new IllegalArgumentException("Private root and integrity provider are required");
        }
        if (!privateRoot.exists() && !privateRoot.mkdirs()) {
            throw new IOException("Cannot create plugin namespace root");
        }
        if (!privateRoot.isDirectory() || Files.isSymbolicLink(privateRoot.toPath())) {
            throw new IOException("Unsafe plugin namespace root");
        }
        this.root = privateRoot.getCanonicalFile();
        this.integrity = integrity;
    }

    public String get(String pluginId, String key) throws IOException {
        validate(pluginId, key);
        synchronized (LOCK) {
            return load(pluginId).get(key);
        }
    }

    public void put(String pluginId, String key, String value) throws IOException {
        validate(pluginId, key);
        if (value == null) throw new IOException("Storage value is required");
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        if (encoded.length > MAX_VALUE_BYTES) throw new IOException("Storage value exceeds 8 KiB");
        synchronized (LOCK) {
            Map<String, String> values = load(pluginId);
            if (!values.containsKey(key) && values.size() >= MAX_ENTRIES) {
                throw new IOException("Plugin storage entry limit reached");
            }
            values.put(key, value);
            write(pluginId, values);
        }
    }

    /** Deletes all plugin-owned data as part of an explicit uninstall. */
    public void clearPlugin(String pluginId) throws IOException {
        if (pluginId == null || !PLUGIN_ID.matcher(pluginId).matches()) {
            throw new IOException("Invalid plugin ID");
        }
        synchronized (LOCK) {
            File file = fileFor(pluginId);
            if (file.exists() && !file.delete()) {
                throw new IOException("Could not remove plugin namespace data");
            }
        }
    }

    public void remove(String pluginId, String key) throws IOException {
        validate(pluginId, key);
        synchronized (LOCK) {
            Map<String, String> values = load(pluginId);
            if (values.remove(key) != null) write(pluginId, values);
        }
    }

    private Map<String, String> load(String pluginId) throws IOException {
        File file = fileFor(pluginId);
        Map<String, String> values = new TreeMap<>();
        if (!file.exists()) return values;
        if (Files.isSymbolicLink(file.toPath()) || !file.isFile()
                || file.length() < 40 || file.length() > MAX_STORE_BYTES + 40L) {
            throw new IOException("Plugin namespace store is corrupt or oversized");
        }
        byte[] envelope = readBounded(file);
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(envelope))) {
            int length = input.readInt();
            if (length < 8 || length > MAX_STORE_BYTES || length != envelope.length - 4 - 32) {
                throw new IOException("Invalid plugin namespace envelope");
            }
            byte[] payload = new byte[length];
            input.readFully(payload);
            byte[] tag = new byte[32];
            input.readFully(tag);
            if (input.available() != 0 || !integrity.verify(payload, tag)) {
                throw new IOException("Plugin namespace integrity check failed");
            }
            decode(payload, values);
        } catch (IOException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new IOException("Plugin namespace store is invalid", exception);
        }
        return values;
    }

    private void decode(byte[] payload, Map<String, String> values) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload))) {
            if (input.readInt() != MAGIC || input.readInt() != FORMAT) {
                throw new IOException("Unsupported plugin namespace format");
            }
            int count = input.readInt();
            if (count < 0 || count > MAX_ENTRIES) throw new IOException("Invalid plugin storage entry count");
            for (int index = 0; index < count; index++) {
                String key = readString(input, MAX_KEY_BYTES);
                String value = readString(input, MAX_VALUE_BYTES);
                if (!KEY.matcher(key).matches() || values.put(key, value) != null) {
                    throw new IOException("Invalid or duplicate plugin storage key");
                }
            }
            if (input.available() != 0) throw new IOException("Trailing plugin storage data");
        }
    }

    private void write(String pluginId, Map<String, String> values) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeInt(MAGIC);
            output.writeInt(FORMAT);
            output.writeInt(values.size());
            for (Map.Entry<String, String> entry : new TreeMap<>(values).entrySet()) {
                writeString(output, entry.getKey(), MAX_KEY_BYTES);
                writeString(output, entry.getValue(), MAX_VALUE_BYTES);
            }
        }
        byte[] payload = bytes.toByteArray();
        if (payload.length > MAX_STORE_BYTES) throw new IOException("Plugin storage quota exceeded");
        byte[] tag = integrity.sign(payload);
        if (tag == null || tag.length != 32) throw new IOException("Invalid plugin storage authentication tag");
        File target = fileFor(pluginId);
        File temporary = File.createTempFile(".namespace-", ".tmp", root);
        try {
            try (DataOutputStream output = new DataOutputStream(new FileOutputStream(temporary))) {
                output.writeInt(payload.length);
                output.write(payload);
                output.write(tag);
                output.flush();
            }
            try (FileOutputStream sync = new FileOutputStream(temporary, true)) {
                sync.getFD().sync();
            }
            try {
                Files.move(temporary.toPath(), target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic plugin storage update unavailable", exception);
            }
            target.setReadable(false, false);
            target.setWritable(false, false);
            target.setReadable(true, true);
            target.setWritable(true, true);
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    private byte[] readBounded(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (output.size() + read > MAX_STORE_BYTES + 40) {
                    throw new IOException("Plugin namespace store exceeds limit");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private File fileFor(String pluginId) throws IOException {
        File file = new File(root, pluginId + ".bin").getCanonicalFile();
        if (!file.getParentFile().equals(root) || Files.isSymbolicLink(file.toPath())) {
            throw new IOException("Unsafe plugin namespace path");
        }
        return file;
    }

    private void validate(String pluginId, String key) throws IOException {
        if (pluginId == null || !PLUGIN_ID.matcher(pluginId).matches()
                || key == null || !KEY.matcher(key).matches()
                || key.getBytes(StandardCharsets.UTF_8).length > MAX_KEY_BYTES) {
            throw new IOException("Invalid plugin namespace identity or key");
        }
    }

    private void writeString(DataOutputStream output, String value, int maximum)
            throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maximum) throw new IOException("Plugin storage field exceeds limit");
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private String readString(DataInputStream input, int maximum) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > maximum || length > input.available()) {
            throw new IOException("Invalid plugin storage field length");
        }
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Invalid plugin storage text encoding");
        }
    }
}
