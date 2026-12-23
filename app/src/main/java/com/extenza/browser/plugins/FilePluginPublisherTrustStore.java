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
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Persistent app-private publisher pins. Every read authenticates the complete
 * sorted record set; corrupt state and missing integrity keys fail closed.
 */
public final class FilePluginPublisherTrustStore implements PluginPublisherTrustStore {
    private static final Object JVM_LOCK = new Object();
    private static final String STORE_NAME = "plugin-publisher-trust.dat";
    private static final String LOCK_NAME = "plugin-publisher-trust.lock";
    private static final int MAX_STORE_BYTES = 256 * 1024;
    private static final int MAX_KEYS = 256;
    private static final Pattern ID = Pattern.compile(
            "^[a-z][a-z0-9]*(?:\\.[a-z][a-z0-9-]*)+$");
    private static final Pattern HASH = Pattern.compile("^[0-9a-f]{64}$");

    private final Path directory;
    private final Path storePath;
    private final Path lockPath;
    private final PluginGrantIntegrity integrity;

    public FilePluginPublisherTrustStore(File appPrivateDirectory,
                                         PluginGrantIntegrity integrity) throws IOException {
        if (appPrivateDirectory == null || integrity == null) {
            throw new IllegalArgumentException("Private directory and integrity are required");
        }
        Path requested = appPrivateDirectory.toPath();
        if (Files.isSymbolicLink(requested)) throw new IOException("Trust directory is a symlink");
        File canonical = appPrivateDirectory.getCanonicalFile();
        if (!canonical.exists() && !canonical.mkdirs()) {
            throw new IOException("Cannot create publisher trust directory");
        }
        if (!canonical.isDirectory()) throw new IOException("Trust path is not a directory");
        directory = canonical.toPath();
        storePath = directory.resolve(STORE_NAME);
        lockPath = directory.resolve(LOCK_NAME);
        this.integrity = integrity;
        restrict(directory.toFile());
    }

    @Override public TrustedPublisherKey find(String publisherId, String keyFingerprint)
            throws IOException {
        validateIdentity(publisherId, keyFingerprint);
        return withLock(() -> {
            KeyRecord record = load().get(recordId(publisherId, keyFingerprint));
            return record == null ? null : record.toPublicKey();
        });
    }

    @Override public void enroll(String publisherId, byte[] x509PublicKey,
                                 String confirmedFingerprint, long enrolledAtEpochMillis)
            throws IOException {
        validatePublisherId(publisherId);
        if (enrolledAtEpochMillis < 0) throw new IOException("Enrollment timestamp is invalid");
        KeyRecord candidate = validatePublicKey(publisherId, x509PublicKey, enrolledAtEpochMillis);
        if (!candidate.fingerprint.equals(confirmedFingerprint)) {
            throw new IOException("Confirmed publisher fingerprint does not match the public key");
        }
        withLock(() -> {
            Map<String, KeyRecord> records = load();
            String id = recordId(publisherId, candidate.fingerprint);
            if (records.containsKey(id)) {
                throw new IOException("Publisher key already exists; revoked/rotated keys cannot be re-enrolled");
            }
            for (KeyRecord record : records.values()) {
                if (record.publisherId.equals(publisherId)
                        && record.state == TrustedPublisherKey.State.ACTIVE) {
                    throw new IOException("Publisher already has an active key; use signed rotation");
                }
            }
            records.put(id, candidate);
            write(records);
            return null;
        });
    }

    @Override public void revoke(String publisherId, String keyFingerprint,
                                 long revokedAtEpochMillis) throws IOException {
        validateIdentity(publisherId, keyFingerprint);
        if (revokedAtEpochMillis < 0) throw new IOException("Revocation timestamp is invalid");
        withLock(() -> {
            Map<String, KeyRecord> records = load();
            String id = recordId(publisherId, keyFingerprint);
            KeyRecord existing = records.get(id);
            if (existing == null) throw new IOException("Publisher key is not enrolled");
            if (existing.state == TrustedPublisherKey.State.REVOKED) return null;
            if (revokedAtEpochMillis < existing.enrolledAt) {
                throw new IOException("Revocation timestamp predates enrollment");
            }
            records.put(id, existing.withState(TrustedPublisherKey.State.REVOKED,
                    revokedAtEpochMillis));
            write(records);
            return null;
        });
    }

    @Override public void rotate(String publisherId, String oldFingerprint,
                                 byte[] newX509PublicKey, String confirmedNewFingerprint,
                                 byte[] oldKeyAuthorization, long rotatedAtEpochMillis)
            throws IOException {
        validateIdentity(publisherId, oldFingerprint);
        if (rotatedAtEpochMillis < 0 || oldKeyAuthorization == null
                || oldKeyAuthorization.length < 8 || oldKeyAuthorization.length > 80) {
            throw new IOException("Rotation authorization or timestamp is invalid");
        }
        KeyRecord replacement = validatePublicKey(publisherId, newX509PublicKey,
                rotatedAtEpochMillis);
        if (!replacement.fingerprint.equals(confirmedNewFingerprint)) {
            throw new IOException("Confirmed replacement fingerprint does not match");
        }
        withLock(() -> {
            Map<String, KeyRecord> records = load();
            String oldId = recordId(publisherId, oldFingerprint);
            KeyRecord old = records.get(oldId);
            if (old == null || old.state != TrustedPublisherKey.State.ACTIVE) {
                throw new IOException("Rotation requires an active old publisher key");
            }
            if (rotatedAtEpochMillis < old.enrolledAt) {
                throw new IOException("Rotation timestamp predates enrollment");
            }
            String newId = recordId(publisherId, replacement.fingerprint);
            if (records.containsKey(newId)) throw new IOException("Replacement key already exists");
            verifyRotationAuthorization(old, publisherId, replacement.fingerprint,
                    oldKeyAuthorization);
            records.put(oldId, old.withState(TrustedPublisherKey.State.ROTATED,
                    rotatedAtEpochMillis));
            records.put(newId, replacement);
            write(records);
            return null;
        });
    }

    /** Exact byte sequence signed by the old key to authorize a key rotation. */
    public static byte[] rotationPayload(String publisherId, String oldFingerprint,
                                         String newFingerprint) {
        return ("EXTENZA-PUBLISHER-KEY-ROTATION-V1\n" + publisherId + "\n"
                + oldFingerprint + "\n" + newFingerprint + "\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    private void verifyRotationAuthorization(KeyRecord old, String publisherId,
                                             String newFingerprint, byte[] authorization)
            throws IOException {
        try {
            PublicKey key = KeyFactory.getInstance("EC")
                    .generatePublic(new X509EncodedKeySpec(old.publicKey));
            if (!(key instanceof ECPublicKey) || !isP256((ECPublicKey) key)) {
                throw new IOException("Stored rotation key is not P-256");
            }
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initVerify(key);
            signature.update(rotationPayload(publisherId, old.fingerprint, newFingerprint));
            if (!signature.verify(authorization)) {
                throw new IOException("Old publisher key did not authorize rotation");
            }
        } catch (GeneralSecurityException exception) {
            throw new IOException("Publisher key rotation verification failed", exception);
        }
    }

    private KeyRecord validatePublicKey(String publisherId, byte[] encoded, long enrolledAt)
            throws IOException {
        if (encoded == null || encoded.length < 1 || encoded.length > 4096) {
            throw new IOException("Publisher public key encoding is invalid");
        }
        try {
            PublicKey publicKey = KeyFactory.getInstance("EC")
                    .generatePublic(new X509EncodedKeySpec(encoded));
            if (!(publicKey instanceof ECPublicKey) || !isP256((ECPublicKey) publicKey)) {
                throw new IOException("Publisher keys must use the P-256 curve");
            }
            byte[] canonical = publicKey.getEncoded();
            return new KeyRecord(publisherId,
                    PluginPackageSignatureVerifier.fingerprint(canonical), canonical,
                    TrustedPublisherKey.State.ACTIVE, enrolledAt, 0);
        } catch (GeneralSecurityException exception) {
            throw new IOException("Publisher public key is invalid", exception);
        }
    }

    private boolean isP256(ECPublicKey key) throws GeneralSecurityException {
        AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
        parameters.init(new ECGenParameterSpec("secp256r1"));
        ECParameterSpec expected = parameters.getParameterSpec(ECParameterSpec.class);
        ECParameterSpec actual = key.getParams();
        return actual.getCurve().equals(expected.getCurve())
                && actual.getGenerator().equals(expected.getGenerator())
                && actual.getOrder().equals(expected.getOrder())
                && actual.getCofactor() == expected.getCofactor();
    }

    private <T> T withLock(IoOperation<T> operation) throws IOException {
        synchronized (JVM_LOCK) {
            if (Files.isSymbolicLink(lockPath)) throw new IOException("Trust lock path is unsafe");
            try (FileChannel channel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                restrict(lockPath.toFile());
                return operation.run();
            }
        }
    }

    private Map<String, KeyRecord> load() throws IOException {
        Map<String, KeyRecord> records = new TreeMap<>();
        if (!Files.exists(storePath)) return records;
        if (Files.isSymbolicLink(storePath) || !Files.isRegularFile(storePath)) {
            throw new IOException("Publisher trust store path is unsafe");
        }
        long length = Files.size(storePath);
        if (length < 1 || length > MAX_STORE_BYTES) throw new IOException("Publisher trust store size is invalid");
        String envelope = decodeUtf8(Files.readAllBytes(storePath));
        String[] lines = envelope.split("\\n", -1);
        if (lines.length != 4 || !"EXTENZA-PUBLISHER-TRUST-ENVELOPE-1".equals(lines[0])
                || !lines[1].startsWith("payload=") || !lines[2].startsWith("mac=")
                || !lines[3].isEmpty()) throw new IOException("Publisher trust envelope is malformed");
        byte[] payload = decode64(lines[1].substring(8));
        byte[] tag = decode64(lines[2].substring(4));
        if (payload.length < 1 || payload.length > MAX_STORE_BYTES || tag.length != 32
                || !integrity.verify(payload, tag)) {
            throw new IOException("Publisher trust store authentication failed");
        }
        String body = decodeUtf8(payload);
        String[] rows = body.split("\\n", -1);
        if (rows.length < 2 || !"EXTENZA-PUBLISHER-TRUST-V1".equals(rows[0])
                || !rows[rows.length - 1].isEmpty() || rows.length - 2 > MAX_KEYS) {
            throw new IOException("Publisher trust payload is malformed");
        }
        String previous = "";
        for (int i = 1; i < rows.length - 1; i++) {
            String[] fields = rows[i].split("\\|", -1);
            if (fields.length != 6) throw new IOException("Publisher key record is malformed");
            String publisher = fields[0], fingerprint = fields[1];
            validateIdentity(publisher, fingerprint);
            String id = recordId(publisher, fingerprint);
            if (id.compareTo(previous) <= 0) throw new IOException("Publisher trust records are not sorted and unique");
            previous = id;
            byte[] encoded = decode64(fields[2]);
            TrustedPublisherKey.State state;
            try { state = TrustedPublisherKey.State.valueOf(fields[3]); }
            catch (IllegalArgumentException exception) { throw new IOException("Publisher key state is invalid"); }
            long enrolled = parseLong(fields[4]), changed = parseLong(fields[5]);
            if (enrolled < 0 || changed < 0 || changed != 0 && changed < enrolled
                    || state == TrustedPublisherKey.State.ACTIVE && changed != 0
                    || state != TrustedPublisherKey.State.ACTIVE && changed == 0) {
                throw new IOException("Publisher key timestamps are invalid");
            }
            KeyRecord validated = validatePublicKey(publisher, encoded, enrolled);
            if (!validated.fingerprint.equals(fingerprint)) {
                throw new IOException("Publisher key fingerprint does not match stored key");
            }
            records.put(id, new KeyRecord(publisher, fingerprint, validated.publicKey,
                    state, enrolled, changed));
        }
        return records;
    }

    private void write(Map<String, KeyRecord> records) throws IOException {
        if (records.size() > MAX_KEYS) throw new IOException("Publisher trust key limit exceeded");
        StringBuilder body = new StringBuilder("EXTENZA-PUBLISHER-TRUST-V1\n");
        for (KeyRecord record : new TreeMap<>(records).values()) {
            body.append(record.publisherId).append('|').append(record.fingerprint).append('|')
                    .append(encode64(record.publicKey)).append('|').append(record.state.name())
                    .append('|').append(record.enrolledAt).append('|').append(record.changedAt).append('\n');
        }
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        byte[] tag = integrity.sign(payload);
        if (tag == null || tag.length != 32) throw new IOException("Trust store authenticator returned invalid MAC");
        String envelope = "EXTENZA-PUBLISHER-TRUST-ENVELOPE-1\npayload="
                + encode64(payload) + "\nmac=" + encode64(tag) + "\n";
        byte[] bytes = envelope.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_STORE_BYTES) throw new IOException("Publisher trust store size limit exceeded");
        Path temp = directory.resolve(".publisher-trust-" + UUID.randomUUID() + ".tmp");
        try {
            try (FileOutputStream output = new FileOutputStream(temp.toFile())) {
                restrict(temp.toFile());
                output.write(bytes);
                output.getFD().sync();
            }
            try {
                Files.move(temp, storePath, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                throw new IOException("Atomic publisher trust store replacement is unavailable", exception);
            }
            restrict(storePath.toFile());
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private String decodeUtf8(byte[] bytes) throws IOException {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw new IOException("Publisher trust store encoding is invalid", exception);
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
            throw new IOException("Publisher trust store base64url is invalid", exception);
        }
    }
    private long parseLong(String value) throws IOException {
        try {
            if (value.isEmpty() || value.length() > 19
                    || value.length() > 1 && value.charAt(0) == '0') throw new NumberFormatException();
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new IOException("Publisher trust timestamp is invalid", exception);
        }
    }
    private void validatePublisherId(String value) throws IOException {
        if (value == null || !ID.matcher(value).matches()) throw new IOException("Publisher ID is invalid");
    }
    private void validateIdentity(String publisher, String fingerprint) throws IOException {
        validatePublisherId(publisher);
        if (fingerprint == null || !HASH.matcher(fingerprint).matches()) {
            throw new IOException("Publisher key fingerprint is invalid");
        }
    }
    private String recordId(String publisher, String fingerprint) {
        return publisher + "|" + fingerprint;
    }
    private void restrict(File file) {
        file.setReadable(false, false);
        file.setWritable(false, false);
        file.setExecutable(false, false);
        file.setReadable(true, true);
        if (file.isDirectory()) file.setExecutable(true, true);
        else file.setWritable(true, true);
    }
    private interface IoOperation<T> { T run() throws IOException; }

    private static final class KeyRecord {
        final String publisherId, fingerprint;
        final byte[] publicKey;
        final TrustedPublisherKey.State state;
        final long enrolledAt, changedAt;
        KeyRecord(String publisherId, String fingerprint, byte[] publicKey,
                  TrustedPublisherKey.State state, long enrolledAt, long changedAt) {
            this.publisherId = publisherId;
            this.fingerprint = fingerprint;
            this.publicKey = publicKey.clone();
            this.state = state;
            this.enrolledAt = enrolledAt;
            this.changedAt = changedAt;
        }
        KeyRecord withState(TrustedPublisherKey.State state, long changedAt) {
            return new KeyRecord(publisherId, fingerprint, publicKey, state, enrolledAt, changedAt);
        }
        TrustedPublisherKey toPublicKey() {
            return new TrustedPublisherKey(publisherId, fingerprint, publicKey, state);
        }
    }
}
