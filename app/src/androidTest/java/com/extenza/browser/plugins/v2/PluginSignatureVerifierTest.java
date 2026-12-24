package com.extenza.browser.plugins.v2;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RunWith(AndroidJUnit4.class)
public final class PluginSignatureVerifierTest {
    private static android.content.Context targetContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
    @Test
    public void testTrustedPublisherSignaturePasses() throws Exception {
        SignedPackage signed = buildSignedPackage("com.example.publisher");
        PluginArchiveValidator.ValidatedArchive archive = validate(signed.file);
        try {
            TrustedPublisherKey trusted = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                    "com.example.publisher", rawPublicKey(signed.keyPair));
            PluginSignatureVerifier.VerificationResult result =
                    new PluginSignatureVerifier().verify(archive, trusted);
            assertTrue(result.getMessage(), result.isVerified());
            assertEquals(trusted.getFingerprint(), result.getPublisherFingerprint());
        } finally {
            archive.discard();
            signed.file.delete();
        }
    }

    @Test
    public void testWrongPublisherKeyIsRejected() throws Exception {
        SignedPackage signed = buildSignedPackage("com.example.publisher");
        PluginArchiveValidator.ValidatedArchive archive = validate(signed.file);
        Ed25519PrivateKeyParameters wrong = new Ed25519PrivateKeyParameters(new SecureRandom());
        try {
            TrustedPublisherKey trusted = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                    "com.example.publisher", rawPublicKey(wrong));
            PluginSignatureVerifier.VerificationResult result =
                    new PluginSignatureVerifier().verify(archive, trusted);
            assertFalse(result.isVerified());
            assertTrue(result.getMessage().contains("invalid"));
        } finally {
            archive.discard();
            signed.file.delete();
        }
    }

    @Test
    public void testPublisherIdentityMustMatchTrustedKey() throws Exception {
        SignedPackage signed = buildSignedPackage("com.example.publisher");
        PluginArchiveValidator.ValidatedArchive archive = validate(signed.file);
        try {
            TrustedPublisherKey trusted = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                    "different-publisher", rawPublicKey(signed.keyPair));
            PluginSignatureVerifier.VerificationResult result =
                    new PluginSignatureVerifier().verify(archive, trusted);
            assertFalse(result.isVerified());
            assertTrue(result.getMessage().contains("publisher ID"));
        } finally {
            archive.discard();
            signed.file.delete();
        }
    }

    private PluginArchiveValidator.ValidatedArchive validate(File file) throws Exception {
        return new PluginArchiveValidator().validateAndExtract(file,
                new File(targetContext().getCacheDir(), "v2-signature-stage"), 1, 35);
    }

    private SignedPackage buildSignedPackage(String publisherId) throws Exception {
        String manifest = "{"
                + "\"formatVersion\":1,"
                + "\"pluginId\":\"com.example.signed\","
                + "\"name\":\"Signed Sample\","
                + "\"version\":\"1.0.0\","
                + "\"publisherId\":\"" + publisherId + "\","
                + "\"publisherDisplayName\":\"Sample Publisher\","
                + "\"minExtenzaApi\":1,\"maxExtenzaApi\":1,"
                + "\"minAndroidSdk\":26,\"settingsSchemaVersion\":1,"
                + "\"entryPoint\":\"runtime/main.js\","
                + "\"requestedCapabilities\":[\"storage.plugin.read\"]}";
        byte[] manifestBytes = manifest.getBytes(StandardCharsets.UTF_8);
        byte[] runtimeBytes = "/* signed test plugin */".getBytes(StandardCharsets.UTF_8);
        TreeMap<String, String> hashes = new TreeMap<>();
        hashes.put("plugin.json", sha256(manifestBytes));
        hashes.put("runtime/main.js", sha256(runtimeBytes));

        JSONObject files = new JSONObject();
        files.put("plugin.json", hashes.get("plugin.json"));
        files.put("runtime/main.js", hashes.get("runtime/main.js"));
        JSONObject integrity = new JSONObject();
        integrity.put("formatVersion", 1);
        integrity.put("files", files);

        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write("EXTENZA-PLUGIN-SIGNATURE-V1\n".getBytes(StandardCharsets.UTF_8));
        payload.write(manifestBytes);
        payload.write('\n');
        for (String name : hashes.keySet()) {
            payload.write(name.getBytes(StandardCharsets.UTF_8));
            payload.write(':');
            payload.write(hashes.get(name).getBytes(StandardCharsets.US_ASCII));
            payload.write('\n');
        }
        Ed25519PrivateKeyParameters privateKey = new Ed25519PrivateKeyParameters(new SecureRandom());
        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, privateKey);
        byte[] payloadBytes = payload.toByteArray();
        signer.update(payloadBytes, 0, payloadBytes.length);
        byte[] signature = signer.generateSignature();

        File archive = new File(targetContext().getCacheDir(),
                "signed-plugin-" + System.nanoTime() + ".extplugin");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            add(zip, "plugin.json", manifestBytes);
            add(zip, "runtime/main.js", runtimeBytes);
            add(zip, "integrity.json", integrity.toString().getBytes(StandardCharsets.UTF_8));
            add(zip, "signature.ed25519", signature);
        }
        return new SignedPackage(archive, privateKey);
    }

    private static byte[] rawPublicKey(Ed25519PrivateKeyParameters privateKey) {
        return privateKey.generatePublicKey().getEncoded();
    }

    private static void add(ZipOutputStream zip, String name, byte[] bytes) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String sha256(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder value = new StringBuilder();
        for (byte item : digest) value.append(String.format(Locale.ROOT, "%02x", item & 0xff));
        return value.toString();
    }

    private static final class SignedPackage {
        final File file;
        final Ed25519PrivateKeyParameters keyPair;
        SignedPackage(File file, Ed25519PrivateKeyParameters keyPair) { this.file = file; this.keyPair = keyPair; }
    }
}
