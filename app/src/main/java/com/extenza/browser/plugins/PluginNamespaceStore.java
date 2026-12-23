package com.extenza.browser.plugins;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Pattern;

/** Bounded, app-private key/value storage isolated by plugin ID. */
public final class PluginNamespaceStore {
    private static final Object LOCK = new Object();
    private static final Pattern PLUGIN_ID =
            Pattern.compile("^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9._-]{1,128}$");
    private static final Pattern FILE_NAME = Pattern.compile("^[0-9a-f]{64}\\.json$");
    private static final int MAX_VALUE_BYTES = 8192;
    private static final int MAX_KEYS = 128;
    private static final long MAX_NAMESPACE_BYTES = 128L * 1024L;

    private final File root;
    private final PluginGrantIntegrity integrity;

    public PluginNamespaceStore(File appPrivateRoot, PluginGrantIntegrity integrity) throws IOException {
        if (appPrivateRoot == null || integrity == null) throw new IllegalArgumentException("Private root and integrity provider are required");
        if (!appPrivateRoot.exists() && !appPrivateRoot.mkdirs()) {
            throw new IOException("Cannot create plugin storage root");
        }
        if (Files.isSymbolicLink(appPrivateRoot.toPath()) || !appPrivateRoot.isDirectory()) {
            throw new IOException("Plugin storage root is unsafe");
        }
        root = appPrivateRoot.getCanonicalFile();
        this.integrity = integrity;
        restrict(root);
    }

    public String read(String pluginId, String key) throws IOException {
        validate(pluginId, key);
        synchronized (LOCK) {
            File directory = namespace(pluginId, false);
            if (directory == null) return null;
            File file = valueFile(directory, key);
            if (!file.exists()) return null;
            String[] fields = readRecord(file);
            if (!key.equals(decode(fields[1]))) throw new IOException("Storage key hash mismatch");
            return decode(fields[2]);
        }
    }

    public void write(String pluginId, String key, String jsonValue) throws IOException {
        validate(pluginId, key);
        if (jsonValue == null || jsonValue.getBytes(StandardCharsets.UTF_8).length > MAX_VALUE_BYTES) {
            throw new IOException("Plugin storage value is missing or exceeds 8 KiB");
        }
        try {
            StrictJsonParser.parse(jsonValue);
        } catch (StrictJsonParser.ParseException exception) {
            throw new IOException("Plugin storage value must be valid JSON", exception);
        }
        synchronized (LOCK) {
            File directory = namespace(pluginId, true);
            File target = valueFile(directory, key);
            long currentBytes = 0;
            int count = 0;
            File[] files = directory.listFiles();
            if (files == null) throw new IOException("Cannot enumerate plugin namespace");
            for (File item : files) {
                if (Files.isSymbolicLink(item.toPath()) || !item.isFile()) {
                    throw new IOException("Plugin namespace contains an unsafe entry");
                }
                if (item.getName().startsWith(".write-")) {
                    if (!item.delete()) throw new IOException("Cannot recover interrupted storage write");
                    continue;
                }
                if (!FILE_NAME.matcher(item.getName()).matches()) {
                    throw new IOException("Plugin namespace contains an unexpected entry");
                }
                count++;
                currentBytes += item.length();
            }
            boolean exists = target.exists();
            if (exists) {
                String[] existingRecord = readRecord(target);
                if (!key.equals(decode(existingRecord[1]))) {
                    throw new IOException("Existing plugin storage record identity mismatch");
                }
            }
            if (!exists && count >= MAX_KEYS) throw new IOException("Plugin storage key limit reached");
            byte[] payload = ("EXTENZA-PLUGIN-STORE-V1\n"
                    + encode(key) + "\n" + encode(jsonValue) + "\n")
                    .getBytes(StandardCharsets.UTF_8);
            byte[] authenticationTag = integrity.sign(payload);
            byte[] record = (Base64.getEncoder().encodeToString(payload) + "\n"
                    + Base64.getEncoder().encodeToString(authenticationTag) + "\n")
                    .getBytes(StandardCharsets.UTF_8);
            long nextBytes = currentBytes - (exists ? target.length() : 0) + record.length;
            if (nextBytes > MAX_NAMESPACE_BYTES) {
                throw new IOException("Plugin storage namespace limit reached");
            }
            File temporary = File.createTempFile(".write-", ".tmp", directory);
            try {
                try (FileOutputStream output = new FileOutputStream(temporary)) {
                    output.write(record);
                    output.flush();
                    output.getFD().sync();
                }
                restrict(temporary);
                try {
                    Files.move(temporary.toPath(), target.toPath(),
                            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException exception) {
                    throw new IOException("Atomic plugin storage writes are unavailable", exception);
                }
                restrict(target);
            } finally {
                if (temporary.exists()) temporary.delete();
            }
        }
    }

    public void remove(String pluginId, String key) throws IOException {
        validate(pluginId, key);
        synchronized (LOCK) {
            File directory = namespace(pluginId, false);
            if (directory == null) return;
            File target = valueFile(directory, key);
            if (Files.isSymbolicLink(target.toPath())) {
                throw new IOException("Plugin storage entry is unsafe");
            }
            if (target.exists() && (!target.isFile() || !target.delete())) {
                throw new IOException("Cannot remove plugin storage entry");
            }
        }
    }

    /** Removes all data for an explicitly uninstalled plugin ID. */
    public void clearPlugin(String pluginId) throws IOException {
        if (pluginId == null || !PLUGIN_ID.matcher(pluginId).matches()) {
            throw new IOException("Invalid plugin ID");
        }
        synchronized (LOCK) {
            File directory = namespace(pluginId, false);
            if (directory == null) return;
            File[] entries = directory.listFiles();
            if (entries == null) throw new IOException("Cannot enumerate plugin namespace");
            for (File entry : entries) {
                if (Files.isSymbolicLink(entry.toPath()) || !entry.isFile() || !entry.delete()) {
                    throw new IOException("Unsafe or undeletable plugin storage entry");
                }
            }
            if (!directory.delete()) throw new IOException("Cannot remove plugin namespace");
        }
    }

    private File namespace(String pluginId, boolean create) throws IOException {
        File directory = new File(root, pluginId);
        if (!directory.exists()) {
            if (!create) return null;
            if (!directory.mkdir()) throw new IOException("Cannot create plugin namespace");
        }
        if (Files.isSymbolicLink(directory.toPath()) || !directory.isDirectory()
                || !directory.getCanonicalFile().getParentFile().equals(root)) {
            throw new IOException("Plugin namespace is unsafe");
        }
        restrict(directory);
        return directory;
    }

    private File valueFile(File directory, String key) throws IOException {
        return new File(directory, sha256(key) + ".json");
    }

    private String[] readRecord(File file) throws IOException {
        if (Files.isSymbolicLink(file.toPath()) || !file.isFile()
                || file.length() < 1 || file.length() > MAX_VALUE_BYTES * 2L + 256L) {
            throw new IOException("Plugin storage record is invalid");
        }
        String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        String[] envelope = text.split("\\n", -1);
        if (envelope.length != 3 || !envelope[2].isEmpty()) {
            throw new IOException("Plugin storage record is corrupt");
        }
        final byte[] payload;
        final byte[] authenticationTag;
        try {
            payload = Base64.getDecoder().decode(envelope[0]);
            authenticationTag = Base64.getDecoder().decode(envelope[1]);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Plugin storage authentication encoding is invalid", exception);
        }
        if (authenticationTag.length != 32 || !integrity.verify(payload, authenticationTag)) {
            throw new IOException("Plugin storage integrity verification failed");
        }
        String decoded = new String(payload, StandardCharsets.UTF_8);
        String[] fields = decoded.split("\\n", -1);
        if (fields.length != 4 || !"EXTENZA-PLUGIN-STORE-V1".equals(fields[0])
                || !fields[3].isEmpty()) throw new IOException("Plugin storage record is corrupt");
        return fields;
    }

    private void validate(String pluginId, String key) throws IOException {
        if (pluginId == null || !PLUGIN_ID.matcher(pluginId).matches()
                || key == null || !KEY.matcher(key).matches()) {
            throw new IOException("Invalid plugin storage identity or key");
        }
    }

    private String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String decode(String value) throws IOException {
        try {
            return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Plugin storage record encoding is invalid", exception);
        }
    }

    private String sha256(String value) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(64);
            for (byte item : digest) {
                result.append(Character.forDigit((item >>> 4) & 15, 16));
                result.append(Character.forDigit(item & 15, 16));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 unavailable", exception);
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
}
