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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Atomic app-private grant store. Reads are uncached so a revocation is visible
 * on the next broker operation. Corrupt data fails closed and requires an
 * explicit host recovery action through resetAfterCorruption().
 */
public final class FilePluginGrantStore implements PluginGrantStore {
    private static final Object JVM_LOCK = new Object();
    private static final String STORE_NAME = "plugin-grants.json";
    private static final String LOCK_NAME = "plugin-grants.lock";
    private static final int SCHEMA_VERSION = 2;
    private static final int PAYLOAD_SCHEMA_VERSION = 1;
    private static final int MAX_STORE_BYTES = 256 * 1024;
    private static final int MAX_GRANTS = 1000;
    private static final Pattern PLUGIN_ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern SEMVER = Pattern.compile(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$");

    private final Path directory;
    private final Path storePath;
    private final Path lockPath;
    private final PluginCapabilityRegistry capabilityRegistry;
    private final PluginGrantIntegrity integrity;

    public FilePluginGrantStore(File appPrivateDirectory,
                                PluginCapabilityRegistry capabilityRegistry,
                                PluginGrantIntegrity integrity) throws IOException {
        if (appPrivateDirectory == null || capabilityRegistry == null || integrity == null) {
            throw new IllegalArgumentException("Private directory and capability registry are required");
        }
        File canonicalDirectory = appPrivateDirectory.getCanonicalFile();
        if (!canonicalDirectory.exists() && !canonicalDirectory.mkdirs()) {
            throw new IOException("Cannot create grant store directory");
        }
        if (!canonicalDirectory.isDirectory()) {
            throw new IOException("Grant store location is not a directory");
        }
        directory = canonicalDirectory.toPath();
        storePath = directory.resolve(STORE_NAME);
        lockPath = directory.resolve(LOCK_NAME);
        this.capabilityRegistry = capabilityRegistry;
        this.integrity = integrity;
        restrictDirectoryPermissions(canonicalDirectory);
    }

    @Override
    public PluginGrant find(String pluginId, String pluginVersion,
                            String capabilityId, int capabilityVersion) throws IOException {
        return withLock(() -> load().get(key(pluginId, pluginVersion,
                capabilityId, capabilityVersion)));
    }

    @Override
    public void save(PluginGrant grant) throws IOException {
        validateGrant(grant);
        withLock(() -> {
            Map<String, PluginGrant> grants = load();
            grants.put(key(grant.getPluginId(), grant.getPluginVersion(),
                    grant.getCapabilityId(), grant.getCapabilityVersion()), grant);
            if (grants.size() > MAX_GRANTS) throw new IOException("Grant store limit exceeded");
            write(grants);
            return null;
        });
    }

    @Override
    public void revoke(String pluginId, String pluginVersion,
                       String capabilityId, int capabilityVersion) throws IOException {
        withLock(() -> {
            Map<String, PluginGrant> grants = load();
            grants.remove(key(pluginId, pluginVersion, capabilityId, capabilityVersion));
            write(grants);
            return null;
        });
    }

    /** Remove every stored grant for a plugin ID across all versions and capabilities. */
    public void revokeAllForPlugin(String pluginId) throws IOException {
        if (pluginId == null || !PLUGIN_ID.matcher(pluginId).matches()) {
            throw new IOException("Invalid plugin ID");
        }
        withLock(() -> {
            Map<String, PluginGrant> grants = load();
            boolean changed = grants.entrySet().removeIf(
                    entry -> pluginId.equals(entry.getValue().getPluginId()));
            if (changed) write(grants);
            return null;
        });
    }

    /** Explicit recovery action: replace a corrupt grant file with an empty store. */
    public void resetAfterCorruption() throws IOException {
        withLock(() -> {
            write(new HashMap<>());
            return null;
        });
    }

    private <T> T withLock(IoOperation<T> operation) throws IOException {
        synchronized (JVM_LOCK) {
            if (Files.isSymbolicLink(lockPath)) {
                throw new IOException("Grant store lock path is not trusted");
            }
            try (FileChannel channel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                restrictPermissions(lockPath.toFile());
                return operation.run();
            }
        }
    }

    private Map<String, PluginGrant> load() throws IOException {
        Map<String, PluginGrant> result = new HashMap<>();
        if (!Files.exists(storePath)) return result;
        if (Files.isSymbolicLink(storePath) || !Files.isRegularFile(storePath)) {
            throw new IOException("Grant store file is not a regular file");
        }
        long size = Files.size(storePath);
        if (size < 1 || size > MAX_STORE_BYTES) {
            throw new IOException("Grant store size is invalid");
        }

        final String json;
        try {
            json = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(Files.readAllBytes(storePath))).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Grant store encoding is invalid");
        }

        final Object parsed;
        try {
            parsed = StrictJsonParser.parse(json);
        } catch (StrictJsonParser.ParseException exception) {
            throw new IOException("Grant store is corrupt");
        }

        Map<String, Object> envelope = object(parsed);
        onlyKeys(envelope, "schemaVersion", "payload", "mac");
        if (integer(envelope.get("schemaVersion")) != SCHEMA_VERSION) {
            throw new IOException("Grant store envelope schema is unsupported");
        }

        final byte[] payloadBytes;
        final byte[] authenticationTag;
        try {
            payloadBytes = Base64.getDecoder().decode(string(envelope.get("payload")));
            authenticationTag = Base64.getDecoder().decode(string(envelope.get("mac")));
        } catch (IllegalArgumentException exception) {
            throw new IOException("Grant store authentication encoding is invalid");
        }
        if (payloadBytes.length < 1 || payloadBytes.length > MAX_STORE_BYTES
                || authenticationTag.length != 32) {
            throw new IOException("Grant store authentication data is invalid");
        }
        if (!integrity.verify(payloadBytes, authenticationTag)) {
            throw new IOException("Grant store integrity verification failed");
        }

        final String payloadJson;
        try {
            payloadJson = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(payloadBytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Grant store payload encoding is invalid");
        }
        final Object payloadParsed;
        try {
            payloadParsed = StrictJsonParser.parse(payloadJson);
        } catch (StrictJsonParser.ParseException exception) {
            throw new IOException("Grant store payload is corrupt");
        }
        Map<String, Object> root = object(payloadParsed);
        onlyKeys(root, "schemaVersion", "grants");
        if (integer(root.get("schemaVersion")) != PAYLOAD_SCHEMA_VERSION) {
            throw new IOException("Grant store payload schema is unsupported");
        }
        List<Object> entries = array(root.get("grants"));
        if (entries.size() > MAX_GRANTS) throw new IOException("Grant store has too many records");

        Set<String> keys = new HashSet<>();
        for (Object entry : entries) {
            Map<String, Object> item = object(entry);
            onlyKeys(item, "pluginId", "pluginVersion", "capabilityId",
                    "capabilityVersion", "scope", "decision", "grantedAt",
                    "expiresAt", "grantPolicyVersion");
            String pluginId = string(item.get("pluginId"));
            String pluginVersion = string(item.get("pluginVersion"));
            String capabilityId = string(item.get("capabilityId"));
            int capabilityVersion = integer(item.get("capabilityVersion"));
            PluginCapabilityRegistry.Definition definition =
                    capabilityRegistry.find(capabilityId);
            if (!PLUGIN_ID.matcher(pluginId).matches()
                    || !SEMVER.matcher(pluginVersion).matches()
                    || definition == null || definition.getVersion() != capabilityVersion) {
                throw new IOException("Grant store contains an unsupported identity or capability");
            }

            PluginCapabilityRegistry.Scope scope;
            PluginGrant.Decision decision;
            try {
                scope = PluginCapabilityRegistry.Scope.valueOf(string(item.get("scope")));
                decision = PluginGrant.Decision.valueOf(string(item.get("decision")));
            } catch (IllegalArgumentException exception) {
                throw new IOException("Grant store contains an invalid decision or scope");
            }
            if (scope != definition.getScope()) {
                throw new IOException("Grant store contains an invalid capability scope");
            }
            long grantedAt = longInteger(item.get("grantedAt"));
            long expiresAt = longInteger(item.get("expiresAt"));
            int policyVersion = integer(item.get("grantPolicyVersion"));
            if (grantedAt < 0 || expiresAt < 0
                    || policyVersion != PluginPermissionBroker.CURRENT_GRANT_POLICY_VERSION) {
                throw new IOException("Grant store contains an invalid grant record");
            }

            PluginGrant grant = new PluginGrant(pluginId, pluginVersion, capabilityId,
                    capabilityVersion, scope, decision, grantedAt, expiresAt, policyVersion);
            String key = key(pluginId, pluginVersion, capabilityId, capabilityVersion);
            if (!keys.add(key)) throw new IOException("Grant store contains duplicate records");
            result.put(key, grant);
        }
        return result;
    }

    private void write(Map<String, PluginGrant> grants) throws IOException {
        if (Files.isSymbolicLink(storePath)) {
            throw new IOException("Grant store target is not trusted");
        }
        List<PluginGrant> ordered = new ArrayList<>(grants.values());
        ordered.sort((left, right) -> key(left.getPluginId(), left.getPluginVersion(),
                left.getCapabilityId(), left.getCapabilityVersion()).compareTo(
                key(right.getPluginId(), right.getPluginVersion(),
                        right.getCapabilityId(), right.getCapabilityVersion())));
        StringBuilder json = new StringBuilder();
        json.append("{\"schemaVersion\":").append(PAYLOAD_SCHEMA_VERSION).append(",\"grants\":[");
        for (int i = 0; i < ordered.size(); i++) {
            if (i > 0) json.append(',');
            PluginGrant grant = ordered.get(i);
            json.append("{")
                    .append("\"pluginId\":").append(quote(grant.getPluginId())).append(',')
                    .append("\"pluginVersion\":").append(quote(grant.getPluginVersion())).append(',')
                    .append("\"capabilityId\":").append(quote(grant.getCapabilityId())).append(',')
                    .append("\"capabilityVersion\":").append(grant.getCapabilityVersion()).append(',')
                    .append("\"scope\":").append(quote(grant.getScope().name())).append(',')
                    .append("\"decision\":").append(quote(grant.getDecision().name())).append(',')
                    .append("\"grantedAt\":").append(grant.getGrantedAtEpochMillis()).append(',')
                    .append("\"expiresAt\":").append(grant.getExpiresAtEpochMillis()).append(',')
                    .append("\"grantPolicyVersion\":").append(grant.getGrantPolicyVersion())
                    .append('}');
        }
        json.append("]}");
        byte[] payloadBytes = json.toString().getBytes(StandardCharsets.UTF_8);
        if (payloadBytes.length > MAX_STORE_BYTES) {
            throw new IOException("Grant store payload size limit exceeded");
        }
        byte[] authenticationTag = integrity.sign(payloadBytes);
        if (authenticationTag == null || authenticationTag.length != 32) {
            throw new IOException("Grant store authenticator returned an invalid tag");
        }
        String envelope = "{\"schemaVersion\":" + SCHEMA_VERSION
                + ",\"payload\":" + quote(Base64.getEncoder().encodeToString(payloadBytes))
                + ",\"mac\":" + quote(Base64.getEncoder().encodeToString(authenticationTag))
                + "}";
        byte[] bytes = envelope.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STORE_BYTES) throw new IOException("Grant store size limit exceeded");

        Path temporary = Files.createTempFile(directory, "plugin-grants-", ".tmp");
        try {
            try (FileOutputStream output = new FileOutputStream(temporary.toFile())) {
                output.write(bytes);
                output.flush();
                output.getFD().sync();
            }
            restrictPermissions(temporary.toFile());
            try {
                Files.move(temporary, storePath, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic grant store replacement is unavailable");
            }
            restrictPermissions(storePath.toFile());
            syncDirectory();
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void syncDirectory() {
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (IOException | UnsupportedOperationException ignored) {
            // The file itself was fsynced before the atomic rename.
        }
    }

    private void validateGrant(PluginGrant grant) throws IOException {
        if (grant == null || grant.getPluginId() == null || grant.getPluginVersion() == null
                || grant.getCapabilityId() == null || grant.getScope() == null
                || grant.getDecision() == null
                || !PLUGIN_ID.matcher(grant.getPluginId()).matches()
                || !SEMVER.matcher(grant.getPluginVersion()).matches()) {
            throw new IOException("Grant record is invalid");
        }
        PluginCapabilityRegistry.Definition definition =
                capabilityRegistry.find(grant.getCapabilityId());
        if (definition == null || definition.getVersion() != grant.getCapabilityVersion()
                || definition.getScope() != grant.getScope()
                || grant.getGrantedAtEpochMillis() < 0
                || grant.getExpiresAtEpochMillis() < 0
                || grant.getGrantPolicyVersion()
                != PluginPermissionBroker.CURRENT_GRANT_POLICY_VERSION) {
            throw new IOException("Grant record is outside the supported policy");
        }
    }

    private Map<String, Object> object(Object value) throws IOException {
        if (!(value instanceof Map)) throw new IOException("Grant store object is invalid");
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) value;
        return result;
    }

    private List<Object> array(Object value) throws IOException {
        if (!(value instanceof List)) throw new IOException("Grant store list is invalid");
        @SuppressWarnings("unchecked")
        List<Object> result = (List<Object>) value;
        return result;
    }

    private String string(Object value) throws IOException {
        if (!(value instanceof String) || ((String) value).isEmpty()) {
            throw new IOException("Grant store string is invalid");
        }
        return (String) value;
    }

    private long longInteger(Object value) throws IOException {
        if (!(value instanceof Long)) throw new IOException("Grant store integer is invalid");
        return (Long) value;
    }

    private int integer(Object value) throws IOException {
        long number = longInteger(value);
        if (number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) {
            throw new IOException("Grant store integer is outside range");
        }
        return (int) number;
    }

    private void onlyKeys(Map<String, Object> map, String... allowed) throws IOException {
        Set<String> permitted = new HashSet<>(Arrays.asList(allowed));
        for (String key : map.keySet()) {
            if (!permitted.contains(key)) throw new IOException("Grant store has an unknown field");
        }
    }

    private String key(String pluginId, String pluginVersion,
                       String capabilityId, int capabilityVersion) {
        return pluginId + "|" + pluginVersion + "|" + capabilityId + "|" + capabilityVersion;
    }

    private String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private void restrictDirectoryPermissions(File file) throws IOException {
        file.setReadable(false, false);
        file.setWritable(false, false);
        file.setExecutable(false, false);
        if (!file.setReadable(true, true) || !file.setWritable(true, true)
                || !file.setExecutable(true, true)) {
            throw new IOException("Cannot restrict grant store directory permissions");
        }
    }

    private void restrictPermissions(File file) throws IOException {
        file.setReadable(false, false);
        file.setWritable(false, false);
        file.setExecutable(false, false);
        if (!file.setReadable(true, true) || !file.setWritable(true, true)) {
            throw new IOException("Cannot restrict grant store permissions");
        }
    }

    private interface IoOperation<T> {
        T run() throws IOException;
    }
}
