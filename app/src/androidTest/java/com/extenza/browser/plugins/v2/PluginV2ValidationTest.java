package com.extenza.browser.plugins.v2;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.json.JSONArray;
import org.json.JSONObject;

@RunWith(AndroidJUnit4.class)
public final class PluginV2ValidationTest {
    @Test
    public void testRepositoryLinkAccepted() {
        PluginSourceLink link = PluginSourceLink.parse("https://github.com/acme/sample-plugin");
        assertEquals(PluginSourceLink.Kind.REPOSITORY, link.getKind());
        assertEquals("acme", link.getOwner());
        assertEquals("sample-plugin", link.getRepository());
    }

    @Test
    public void testReleaseTagLinkAccepted() {
        PluginSourceLink link = PluginSourceLink.parse(
                "https://github.com/acme/sample-plugin/releases/tag/v1.2.3");
        assertEquals(PluginSourceLink.Kind.RELEASE, link.getKind());
        assertEquals("v1.2.3", link.getTag());
    }

    @Test
    public void testDirectPluginAssetAccepted() {
        PluginSourceLink link = PluginSourceLink.parse(
                "https://github.com/acme/sample-plugin/releases/download/v1.2.3/sample.extplugin");
        assertEquals(PluginSourceLink.Kind.RELEASE_ASSET, link.getKind());
    }

    @Test
    public void testNonGithubAndHttpLinksRejected() {
        assertRejected("http://github.com/acme/sample-plugin");
        assertRejected("https://example.com/acme/sample-plugin");
        assertRejected("https://github.com.evil.example/acme/sample-plugin");
        assertRejected("https://user@github.com/acme/sample-plugin");
    }

    @Test
    public void testUnsupportedAssetRejected() {
        assertRejected("https://github.com/acme/sample-plugin/releases/download/v1.2.3/sample.apk");
    }

    @Test
    public void testRedirectAllowlist() {
        assertTrue(PluginSourceLink.isAllowedAssetRedirect(
                "https://release-assets.githubusercontent.com/file"));
        assertTrue(PluginSourceLink.isAllowedAssetRedirect(
                "https://github.com/acme/sample/releases/download/v1.0.0/sample.extplugin"));
        assertFalse(PluginSourceLink.isAllowedAssetRedirect("https://example.com/file"));
        assertFalse(PluginSourceLink.isAllowedAssetRedirect("http://objects.githubusercontent.com/file"));
    }

    @Test
    public void testValidManifestAccepted() throws Exception {
        PluginManifestValidator.Manifest manifest = new PluginManifestValidator().validate(
                validManifest().toString(), 1, 35);
        assertEquals("com.example.sample", manifest.getId());
        assertEquals("1.2.3", manifest.getVersion());
        assertEquals(1, manifest.getCapabilities().size());
    }

    @Test
    public void testDuplicateManifestKeysRejected() throws Exception {
        String json = validManifest().toString();
        String duplicate = json.replaceFirst("\\\"formatVersion\\\":1",
                "\\\"formatVersion\\\":1,\\\"formatVersion\\\":1");
        try {
            new PluginManifestValidator().validate(duplicate, 1, 35);
            fail("Duplicate JSON keys must be rejected.");
        } catch (PluginManifestValidator.IOExceptionLike expected) {
            assertTrue(expected.getMessage().contains("ambiguous"));
        }
    }

    @Test
    public void semanticVersionsUseNumericAndPrereleasePrecedence() {
        assertTrue(PluginVersion.parse("1.10.0").compareTo(PluginVersion.parse("1.9.9")) > 0);
        assertTrue(PluginVersion.parse("2.0.0").compareTo(PluginVersion.parse("1.99.99")) > 0);
        assertTrue(PluginVersion.parse("1.0.0").compareTo(PluginVersion.parse("1.0.0-rc.9")) > 0);
        assertTrue(PluginVersion.parse("1.0.0-rc.10").compareTo(
                PluginVersion.parse("1.0.0-rc.2")) > 0);
        assertEquals(0, PluginVersion.parse("1.2.3+build.1").compareTo(
                PluginVersion.parse("1.2.3+build.99")));
    }

    @Test
    public void semanticVersionsRejectAmbiguousForms() {
        assertFalse(PluginVersion.isValid("01.2.3"));
        assertFalse(PluginVersion.isValid("1.2"));
        assertFalse(PluginVersion.isValid("1.2.3-01"));
        assertFalse(PluginVersion.isValid("1.2.3-"));
        assertFalse(PluginVersion.isValid("1.2.3+"));
    }

    @Test
    public void testUnknownCapabilityRejected() throws Exception {
        JSONObject manifest = validManifest();
        JSONArray capabilities = new JSONArray();
        capabilities.put("android.device.admin");
        manifest.put("requestedCapabilities", capabilities);
        try {
            new PluginManifestValidator().validate(manifest.toString(), 1, 35);
            fail("Unknown capability must be rejected.");
        } catch (PluginManifestValidator.IOExceptionLike expected) {
            assertTrue(expected.getMessage().contains("Unsupported capability"));
        }
    }

    @Test
    public void testIncompatibleApiRejected() throws Exception {
        try {
            new PluginManifestValidator().validate(validManifest().toString(), 2, 35);
            fail("Incompatible API must be rejected.");
        } catch (PluginManifestValidator.IOExceptionLike expected) {
            assertTrue(expected.getMessage().contains("incompatible"));
        }
    }

    private JSONObject validManifest() throws Exception {
        JSONObject manifest = new JSONObject();
        manifest.put("formatVersion", 1);
        manifest.put("pluginId", "com.example.sample");
        manifest.put("name", "Sample Plugin");
        manifest.put("version", "1.2.3");
        manifest.put("publisherId", "com.example.publisher");
        manifest.put("publisherDisplayName", "Example Publisher");
        manifest.put("minExtenzaApi", 1);
        manifest.put("maxExtenzaApi", 1);
        manifest.put("minAndroidSdk", 26);
        manifest.put("settingsSchemaVersion", 1);
        manifest.put("entryPoint", "runtime/main.js");
        manifest.put("description", "Test plugin.");
        JSONArray capabilities = new JSONArray();
        capabilities.put("storage.plugin.read");
        manifest.put("requestedCapabilities", capabilities);
        return manifest;
    }

    private void assertRejected(String url) {
        try {
            PluginSourceLink.parse(url);
            fail("Expected URL to be rejected: " + url);
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }
}
