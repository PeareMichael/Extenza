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
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RunWith(AndroidJUnit4.class)
public final class PluginArchiveValidatorTest {
    private static android.content.Context targetContext() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }
    @Test
    public void testValidArchiveIsValidatedButNotTrustedOrInstallable() throws Exception {
        File archive = buildArchive(false, false);
        PluginArchiveValidator.ValidatedArchive result = new PluginArchiveValidator()
                .validateAndExtract(archive, new File(targetContext().getCacheDir(), "v2-plugin-stage"),
                        1, 35);
        try {
            assertEquals("com.example.sample", result.getManifest().getId());
            assertFalse(result.isPublisherVerified());
            assertFalse(result.isInstallable());
            assertEquals(64, result.getSignature().length);
        } finally {
            result.discard();
            archive.delete();
        }
    }

    @Test
    public void testTamperedFileRejected() throws Exception {
        File archive = buildArchive(true, false);
        try {
            new PluginArchiveValidator().validateAndExtract(archive,
                    new File(targetContext().getCacheDir(), "v2-plugin-stage"), 1, 35);
            fail("Tampered package content must be rejected.");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("integrity"));
        } finally {
            archive.delete();
        }
    }

    @Test
    public void testTraversalPathRejected() throws Exception {
        File archive = buildArchive(false, true);
        try {
            new PluginArchiveValidator().validateAndExtract(archive,
                    new File(targetContext().getCacheDir(), "v2-plugin-stage"), 1, 35);
            fail("Path traversal must be rejected.");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("unsafe path")
                    || expected.getMessage().contains("traversal"));
        } finally {
            archive.delete();
        }
    }

    @Test
    public void testCaseCollidingPathsRejected() throws Exception {
        File archive = buildArchive(false, false, true);
        try {
            new PluginArchiveValidator().validateAndExtract(archive,
                    new File(targetContext().getCacheDir(), "v2-plugin-stage"), 1, 35);
            fail("Case-colliding paths must be rejected.");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("duplicate")
                    || expected.getMessage().contains("case-colliding"));
        } finally {
            archive.delete();
        }
    }

    private File buildArchive(boolean tamper, boolean traversal) throws Exception {
        return buildArchive(tamper, traversal, false);
    }

    private File buildArchive(boolean tamper, boolean traversal, boolean caseCollision) throws Exception {
        String manifest = "{"
                + "\"formatVersion\":1,"
                + "\"pluginId\":\"com.example.sample\","
                + "\"name\":\"Sample\","
                + "\"version\":\"1.0.0\","
                + "\"publisherId\":\"sample-publisher\","
                + "\"publisherDisplayName\":\"Sample Publisher\","
                + "\"minExtenzaApi\":1,\"maxExtenzaApi\":1,"
                + "\"minAndroidSdk\":26,\"settingsSchemaVersion\":1,"
                + "\"entryPoint\":\"runtime/main.js\","
                + "\"requestedCapabilities\":[\"storage.plugin.read\"],"
                + "\"description\":\"Test\"}";
        byte[] manifestBytes = manifest.getBytes(StandardCharsets.UTF_8);
        byte[] runtimeBytes = "/* test plugin */".getBytes(StandardCharsets.UTF_8);
        String manifestHash = sha256(manifestBytes);
        String runtimeHash = tamper ? repeat("0", 64) : sha256(runtimeBytes);
        JSONObject files = new JSONObject();
        files.put("plugin.json", manifestHash);
        files.put("runtime/main.js", runtimeHash);
        byte[] lowerAsset = "icon-a".getBytes(StandardCharsets.UTF_8);
        byte[] upperAsset = "icon-b".getBytes(StandardCharsets.UTF_8);
        if (caseCollision) {
            files.put("assets/icon.png", sha256(lowerAsset));
            files.put("assets/Icon.png", sha256(upperAsset));
        }
        JSONObject integrity = new JSONObject();
        integrity.put("formatVersion", 1);
        integrity.put("files", files);
        byte[] signature = new byte[64];

        File archive = new File(targetContext().getCacheDir(), "plugin-test-" + System.nanoTime() + ".extplugin");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            if (traversal) add(zip, "../outside.txt", new byte[] {1});
            add(zip, "plugin.json", manifestBytes);
            add(zip, "runtime/main.js", runtimeBytes);
            if (caseCollision) {
                add(zip, "assets/icon.png", lowerAsset);
                add(zip, "assets/Icon.png", upperAsset);
            }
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
        StringBuilder value = new StringBuilder();
        for (byte item : digest) value.append(String.format(Locale.ROOT, "%02x", item & 0xff));
        return value.toString();
    }

    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
    }
}
