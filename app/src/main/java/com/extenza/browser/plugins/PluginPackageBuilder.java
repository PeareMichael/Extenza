package com.extenza.browser.plugins;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds, signs and validates a self-contained EXTENZA JavaScript plugin package. */
public final class PluginPackageBuilder {
    public static final String LOCAL_PUBLISHER_ID = "com.extenza.local.publisher";
    public static final String LOCAL_PUBLISHER_NAME = "EXTENZA Local Publisher";
    private static final int MAX_SOURCE_BYTES = 512 * 1024;
    private static final int MAX_CAPABILITIES = 16;
    private static final byte[] PLACEHOLDER_SIGNATURE = new byte[70];

    private final PluginPackageValidator validator;
    private final PluginCapabilityRegistry capabilityRegistry;
    private final PluginPublisherSigner signer;
    private final PluginPublisherTrustStore trustStore;
    private final PluginPackageSignatureVerifier signatureVerifier;

    public PluginPackageBuilder(PluginPackageValidator validator,
            PluginCapabilityRegistry capabilityRegistry, PluginPublisherSigner signer,
            PluginPublisherTrustStore trustStore,
            PluginPackageSignatureVerifier signatureVerifier) {
        if (validator == null || capabilityRegistry == null || signer == null
                || trustStore == null || signatureVerifier == null) {
            throw new IllegalArgumentException("Plugin builder dependencies are required");
        }
        this.validator = validator;
        this.capabilityRegistry = capabilityRegistry;
        this.signer = signer;
        this.trustStore = trustStore;
        this.signatureVerifier = signatureVerifier;
    }

    public BuildResult build(String pluginId, String name, String version, String description,
            String source, List<CapabilitySpec> requestedCapabilities, File outputDirectory)
            throws IOException, PluginPackageValidator.ValidationException {
        if (source == null || outputDirectory == null) throw new IOException("Plugin source/output directory is required");
        byte[] sourceBytes = source.getBytes(StandardCharsets.UTF_8);
        if (sourceBytes.length < 1 || sourceBytes.length > MAX_SOURCE_BYTES) {
            throw new IOException("Plugin source must be between 1 byte and 512 KiB");
        }
        if (description == null || description.length() > 256) {
            throw new IOException("Plugin description exceeds 256 characters");
        }
        List<CapabilitySpec> capabilities = validateCapabilities(requestedCapabilities);
        byte[] publicKey = signer.getPublicKeyEncoded();
        String fingerprint = PluginPackageSignatureVerifier.fingerprint(publicKey);
        String sourceHash = sha256(sourceBytes);
        String placeholder = base64(PLACEHOLDER_SIGNATURE);

        byte[] unsignedArchive = zip(manifest(pluginId, name, version, description,
                capabilities, sourceBytes.length, sourceHash, publicKey, fingerprint, placeholder),
                sourceBytes);
        PluginPackageValidator.Result unsigned = validator.validate(
                new ByteArrayInputStream(unsignedArchive));
        byte[] signature = signer.sign(unsigned.getSignaturePayload());
        String signatureValue = base64(signature);

        byte[] signedArchive = zip(manifest(pluginId, name, version, description,
                capabilities, sourceBytes.length, sourceHash, publicKey, fingerprint, signatureValue),
                sourceBytes);
        if (signedArchive.length > PluginPackageValidator.MAX_ARCHIVE_BYTES) {
            throw new IOException("Created plugin package exceeds compressed archive limit");
        }
        PluginPackageValidator.Result validated = validator.validate(
                new ByteArrayInputStream(signedArchive));
        ensureLocalPublisherTrusted(publicKey, fingerprint);
        PluginPackageSignatureVerifier.Result verification = signatureVerifier.verify(validated);
        if (!verification.isVerified()) {
            throw new IOException("New plugin signature did not verify: " + verification.getStatus());
        }

        File canonicalDirectory = outputDirectory.getCanonicalFile();
        if (!canonicalDirectory.exists() && !canonicalDirectory.mkdirs()) {
            throw new IOException("Cannot create plugin build directory");
        }
        if (!canonicalDirectory.isDirectory()) throw new IOException("Plugin build path is not a directory");
        File archive = File.createTempFile("extenza-created-plugin-", ".zip", canonicalDirectory);
        try (FileOutputStream output = new FileOutputStream(archive)) {
            output.write(signedArchive);
            output.flush();
            output.getFD().sync();
        } catch (IOException exception) {
            archive.delete();
            throw exception;
        }
        return new BuildResult(archive, validated, fingerprint);
    }

    private void ensureLocalPublisherTrusted(byte[] publicKey, String fingerprint) throws IOException {
        PluginPublisherTrustStore.TrustedPublisherKey trusted =
                trustStore.find(LOCAL_PUBLISHER_ID, fingerprint);
        if (trusted == null) {
            trustStore.enroll(LOCAL_PUBLISHER_ID, publicKey, fingerprint, System.currentTimeMillis());
            trusted = trustStore.find(LOCAL_PUBLISHER_ID, fingerprint);
        }
        if (trusted == null || trusted.getState()
                != PluginPublisherTrustStore.TrustedPublisherKey.State.ACTIVE
                || !java.util.Arrays.equals(publicKey, trusted.getX509PublicKey())) {
            throw new IOException("EXTENZA local publisher key is not active and trusted");
        }
    }

    private List<CapabilitySpec> validateCapabilities(List<CapabilitySpec> requested)
            throws IOException {
        if (requested == null) return Collections.emptyList();
        if (requested.size() > MAX_CAPABILITIES) throw new IOException("Too many plugin capabilities");
        List<CapabilitySpec> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (CapabilitySpec capability : requested) {
            if (capability == null || capability.id == null
                    || !capabilityRegistry.supports(capability.id, capability.version)
                    || capability.reason == null || capability.reason.trim().isEmpty()
                    || capability.reason.length() > 160 || !seen.add(capability.id)) {
                throw new IOException("Plugin capability request is invalid or duplicated");
            }
            result.add(capability);
        }
        result.sort((left, right) -> left.id.compareTo(right.id));
        return result;
    }

    private String manifest(String id, String name, String version, String description,
            List<CapabilitySpec> capabilities, int sourceBytes, String sourceHash,
            byte[] publicKey, String fingerprint, String signature) throws IOException {
        StringBuilder json = new StringBuilder(2048);
        json.append('{')
                .append("\"manifestVersion\":1,")
                .append("\"id\":").append(quote(id)).append(',')
                .append("\"version\":").append(quote(version)).append(',')
                .append("\"name\":").append(quote(name)).append(',')
                .append("\"description\":").append(quote(description)).append(',')
                .append("\"publisher\":{\"id\":").append(quote(LOCAL_PUBLISHER_ID))
                .append(",\"displayName\":").append(quote(LOCAL_PUBLISHER_NAME)).append("},")
                .append("\"entry\":\"plugin/main.js\",")
                .append("\"runtime\":{\"name\":\"extenza-js\",\"apiVersion\":\"1\"},")
                .append("\"apiCompatibility\":{\"minimum\":\"1.0.0\",\"maximumExclusive\":\"2.0.0\"},")
                .append("\"requestedCapabilities\":[");
        for (int index = 0; index < capabilities.size(); index++) {
            if (index > 0) json.append(',');
            CapabilitySpec item = capabilities.get(index);
            json.append("{\"id\":").append(quote(item.id))
                    .append(",\"version\":").append(item.version)
                    .append(",\"reason\":").append(quote(item.reason)).append('}');
        }
        json.append("],\"dependencies\":[],")
                .append("\"files\":[{\"path\":\"plugin/main.js\",\"size\":")
                .append(sourceBytes).append(",\"sha256\":").append(quote(sourceHash)).append("}],")
                .append("\"dataSchemaVersion\":1,")
                .append("\"signature\":{\"algorithm\":\"SHA256withECDSA\",")
                .append("\"keyFingerprint\":").append(quote(fingerprint)).append(',')
                .append("\"publicKey\":").append(quote(base64(publicKey))).append(',')
                .append("\"value\":").append(quote(signature)).append("}}");
        return json.toString();
    }

    private byte[] zip(String manifest, byte[] source) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            put(zip, "manifest.json", manifest.getBytes(StandardCharsets.UTF_8));
            put(zip, "plugin/main.js", source);
        }
        return output.toByteArray();
    }

    private void put(ZipOutputStream zip, String path, byte[] bytes) throws IOException {
        ZipEntry entry = new ZipEntry(path);
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }

    private String quote(String value) throws IOException {
        if (value == null) throw new IOException("Plugin metadata is missing");
        StringBuilder out = new StringBuilder(value.length() + 2).append('"');
        for (int index = 0; index < value.length(); index++) {
            char c = value.charAt(index);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else if (Character.isHighSurrogate(c)) {
                        if (index + 1 >= value.length()
                                || !Character.isLowSurrogate(value.charAt(index + 1))) {
                            throw new IOException("Plugin metadata contains invalid Unicode");
                        }
                        out.append(c).append(value.charAt(++index));
                    } else if (Character.isLowSurrogate(c)) {
                        throw new IOException("Plugin metadata contains invalid Unicode");
                    } else out.append(c);
            }
        }
        return out.append('"').toString();
    }

    private String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(byte[] bytes) throws IOException {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder out = new StringBuilder(64);
            for (byte value : hash) out.append(String.format("%02x", value & 0xff));
            return out.toString();
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 is unavailable", exception);
        }
    }

    public static final class CapabilitySpec {
        private final String id;
        private final int version;
        private final String reason;
        public CapabilitySpec(String id, int version, String reason) {
            this.id = id;
            this.version = version;
            this.reason = reason;
        }
        public String getId() { return id; }
        public int getVersion() { return version; }
        public String getReason() { return reason; }
    }

    public static final class BuildResult {
        private final File archive;
        private final PluginPackageValidator.Result validatedPackage;
        private final String publisherFingerprint;
        BuildResult(File archive, PluginPackageValidator.Result validatedPackage,
                    String publisherFingerprint) {
            this.archive = archive;
            this.validatedPackage = validatedPackage;
            this.publisherFingerprint = publisherFingerprint;
        }
        public File getArchive() { return archive; }
        public PluginPackageValidator.Result getValidatedPackage() { return validatedPackage; }
        public String getPublisherFingerprint() { return publisherFingerprint; }
    }
}
