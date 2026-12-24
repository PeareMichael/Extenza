package com.extenza.browser.plugins.v2;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

import android.content.Context;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.TreeMap;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;

@RunWith(AndroidJUnit4.class)
public final class PluginV2PackageStoreTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test
    public void testTrustedPackageInstallsDisabledAndCanBeRemoved() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String publisher = "com.example.pub" + suffix.substring(0, 8);
        String pluginId = "com.example.plugin" + suffix.substring(0, 8);
        Ed25519PrivateKeyParameters key = new Ed25519PrivateKeyParameters(new SecureRandom());
        TrustedPublisherKey trusted = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisher, key.generatePublicKey().getEncoded());
        assertTrue(PluginPublisherTrustStore.trustAfterExplicitApproval(context(), trusted));

        File root = new File(context().getFilesDir(), "v2-store-test-" + suffix);
        File archive = createSignedArchive(pluginId, publisher, key);
        PluginV2PackageStore store = new PluginV2PackageStore(context(), root);
        try {
            PluginV2PackageStore.InstalledPackage installed = store.installVerified(archive);
            assertTrue(installed.isPublisherVerified());
            assertFalse(installed.isEnabled());
            assertEquals(pluginId, installed.getManifest().getId());

            PluginV2PackageStore.ScanResult scan = store.scan();
            assertEquals(1, scan.getInstalled().size());
            assertTrue(scan.getInstalled().get(0).isPublisherVerified());
            assertFalse(scan.getInstalled().get(0).isEnabled());

            store.uninstall(pluginId, "1.0.0");
            assertEquals(0, store.scan().getInstalled().size());
        } finally {
            PluginPublisherTrustStore.revokePublisher(context(), publisher);
            archive.delete();
        }
    }

    @Test
    public void testUnknownPublisherCannotInstall() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String publisher = "com.example.unknown" + suffix.substring(0, 8);
        String pluginId = "com.example.unknownplugin" + suffix.substring(0, 8);
        Ed25519PrivateKeyParameters key = new Ed25519PrivateKeyParameters(new SecureRandom());
        File root = new File(context().getFilesDir(), "v2-store-test-" + suffix);
        File archive = createSignedArchive(pluginId, publisher, key);
        try {
            PluginV2PackageStore store = new PluginV2PackageStore(context(), root);
            try {
                store.installVerified(archive);
                fail("Unknown publisher must not be installed.");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("not trusted"));
            }
        } finally {
            archive.delete();
        }
    }

    @Test
    public void testRevokedPublisherIsQuarantinedOnEveryScan() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String publisher = "com.example.revoke" + suffix.substring(0, 8);
        String pluginId = "com.example.revokedplugin" + suffix.substring(0, 8);
        Ed25519PrivateKeyParameters key = new Ed25519PrivateKeyParameters(new SecureRandom());
        TrustedPublisherKey trusted = TrustedPublisherKey.acceptAfterExplicitUserApproval(
                publisher, key.generatePublicKey().getEncoded());
        assertTrue(PluginPublisherTrustStore.trustAfterExplicitApproval(context(), trusted));

        File root = new File(context().getFilesDir(), "v2-store-test-" + suffix);
        File archive = createSignedArchive(pluginId, publisher, key);
        PluginV2PackageStore store = new PluginV2PackageStore(context(), root);
        try {
            store.installVerified(archive);
            assertTrue(PluginPublisherTrustStore.revokePublisher(context(), publisher));
            PluginV2PackageStore.ScanResult scan = store.scan();
            assertEquals(1, scan.getInstalled().size());
            assertFalse(scan.getInstalled().get(0).isPublisherVerified());
            assertTrue(scan.getInstalled().get(0).getStatus().contains("quarantined"));
        } finally {
            try { store.uninstall(pluginId, "1.0.0"); } catch (Exception ignored) { }
            archive.delete();
        }
    }

    private File createSignedArchive(String pluginId, String publisherId,
            Ed25519PrivateKeyParameters privateKey) throws Exception {
        String manifest = "{"
                + "\"formatVersion\":1,"
                + "\"pluginId\":\"" + pluginId + "\","
                + "\"name\":\"Store Test Plugin\","
                + "\"version\":\"1.0.0\","
                + "\"publisherId\":\"" + publisherId + "\","
                + "\"publisherDisplayName\":\"Store Test Publisher\","
                + "\"minExtenzaApi\":1,\"maxExtenzaApi\":1,"
                + "\"minAndroidSdk\":26,\"settingsSchemaVersion\":1,"
                + "\"entryPoint\":\"runtime/main.js\","
                + "\"requestedCapabilities\":[\"storage.plugin.read\"]}";
        byte[] manifestBytes = manifest.getBytes(StandardCharsets.UTF_8);
        byte[] runtimeBytes = "/* store fixture */".getBytes(StandardCharsets.UTF_8);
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
        byte[] payloadBytes = payload.toByteArray();
        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, privateKey);
        signer.update(payloadBytes, 0, payloadBytes.length);
        byte[] signature = signer.generateSignature();

        File archive = new File(context().getCacheDir(),
                "v2-store-fixture-" + System.nanoTime() + ".extplugin");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            add(zip, "plugin.json", manifestBytes);
            add(zip, "runtime/main.js", runtimeBytes);
            add(zip, "integrity.json", integrity.toString().getBytes(StandardCharsets.UTF_8));
            add(zip, "signature.ed25519", signature);
        }
        return archive;
    }

    private static void add(ZipOutputStream zip, String name, byte[] bytes) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String sha256(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder value = new StringBuilder(64);
        for (byte item : digest) value.append(String.format(Locale.ROOT, "%02x", item & 0xff));
        return value.toString();
    }
}
