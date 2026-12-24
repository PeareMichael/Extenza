package com.extenza.browser.updates;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
public final class GitHubBrowserUpdateReleaseTest {
    private JSONObject release() throws Exception {
        JSONObject asset = new JSONObject();
        asset.put("name", "extenza-v0.2.1.apk");
        asset.put("browser_download_url",
                "https://github.com/PeareMichael/Extenza/releases/download/v0.2.1/extenza-v0.2.1.apk");
        asset.put("digest", "sha256:" + repeat("a", 64));
        asset.put("size", 2048);
        JSONArray assets = new JSONArray().put(asset);
        JSONObject release = new JSONObject();
        release.put("draft", false);
        release.put("prerelease", false);
        release.put("tag_name", "v0.2.1");
        release.put("name", "EXTENZA 0.2.1");
        release.put("body", "Bug fixes\nversionCode: 3\n");
        release.put("assets", assets);
        return release;
    }

    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder(value.length() * count);
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
    }

    @Test public void parsesStableReleaseWithDigestAndVersionCode() throws Exception {
        GitHubBrowserUpdateRelease parsed = GitHubBrowserUpdateRelease.parse(release());
        assertEquals("0.2.1", parsed.getVersionName());
        assertEquals(3L, parsed.getVersionCode());
        assertEquals(repeat("a", 64), parsed.getSha256());
        assertEquals(2048L, parsed.getAssetBytes());
    }

    @Test public void rejectsMultipleApkAssets() throws Exception {
        JSONObject release = release();
        release.getJSONArray("assets").put(new JSONObject(release.getJSONArray("assets").getJSONObject(0).toString())
                .put("name", "second.apk"));
        try {
            GitHubBrowserUpdateRelease.parse(release);
            fail("Multiple APKs must be rejected.");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsMissingOrInvalidDigest() throws Exception {
        JSONObject release = release();
        release.getJSONArray("assets").getJSONObject(0).put("digest", "sha1:bad");
        try {
            GitHubBrowserUpdateRelease.parse(release);
            fail("Invalid digest must be rejected.");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsDuplicateVersionCodeMetadata() throws Exception {
        JSONObject release = release();
        release.put("body", "versionCode: 3\nversionCode: 4");
        try {
            GitHubBrowserUpdateRelease.parse(release);
            fail("Duplicate versionCode must be rejected.");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsPrereleases() throws Exception {
        JSONObject release = release();
        release.put("prerelease", true);
        try {
            GitHubBrowserUpdateRelease.parse(release);
            fail("Prereleases must be rejected.");
        } catch (IllegalArgumentException expected) { }
    }
}
