package com.extenza.browser.updates;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Strict parser for the GitHub Releases API response used by the browser
 * updater. This resolves metadata only; it never installs or trusts an APK.
 */
public final class GitHubBrowserUpdateRelease {
    private static final Pattern VERSION_CODE = Pattern.compile(
            "(?m)^\\s*versionCode\\s*:\\s*([1-9][0-9]{0,8})\\s*$");
    private static final Pattern APK_NAME = Pattern.compile(
            "(?i)^extenza-v([0-9]+\\.[0-9]+\\.[0-9]+)\\.apk$");

    private final String tagName;
    private final String versionName;
    private final long versionCode;
    private final String releaseNotes;
    private final String downloadUrl;
    private final String sha256;
    private final long assetBytes;

    private GitHubBrowserUpdateRelease(String tagName, String versionName, long versionCode,
            String releaseNotes, String downloadUrl, String sha256, long assetBytes) {
        this.tagName = tagName;
        this.versionName = versionName;
        this.versionCode = versionCode;
        this.releaseNotes = releaseNotes;
        this.downloadUrl = downloadUrl;
        this.sha256 = sha256;
        this.assetBytes = assetBytes;
    }

    /**
     * Accepts one stable GitHub Release API object. The release body must
     * contain an explicit versionCode line and the APK asset must expose
     * GitHub's SHA-256 digest. Ambiguous or unverifiable releases are rejected.
     */
    public static GitHubBrowserUpdateRelease parse(JSONObject release) throws JSONException {
        if (release == null || release.optBoolean("draft", true)
                || release.optBoolean("prerelease", true)) {
            throw new IllegalArgumentException("Draft or prerelease updates are not accepted.");
        }
        String tag = required(release, "tag_name", 100);
        String name = required(release, "name", 160);
        String body = release.optString("body", "");
        Matcher versionCodeMatcher = VERSION_CODE.matcher(body);
        if (!versionCodeMatcher.find()) {
            throw new IllegalArgumentException("Release notes must contain exactly one versionCode: N line.");
        }
        String versionCodeText = versionCodeMatcher.group(1);
        if (versionCodeMatcher.find()) {
            throw new IllegalArgumentException("Release notes must contain exactly one versionCode: N line.");
        }
        long versionCode;
        try {
            versionCode = Long.parseLong(versionCodeText);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Release versionCode is invalid.", exception);
        }
        String versionName = tag.startsWith("v") ? tag.substring(1) : tag;
        if (!versionName.matches("[0-9]+\\.[0-9]+\\.[0-9]+")
                || !name.toLowerCase(Locale.ROOT).contains(versionName.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Release tag and title do not identify a numeric app version.");
        }

        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) throw new IllegalArgumentException("Release assets are missing.");
        JSONObject selected = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String assetName = asset.optString("name", "");
            if (assetName.toLowerCase(Locale.ROOT).endsWith(".apk")) {
                if (selected != null) throw new IllegalArgumentException("Release contains multiple APK assets.");
                selected = asset;
            }
        }
        if (selected == null) throw new IllegalArgumentException("Release has no APK asset.");
        String assetName = required(selected, "name", 160);
        Matcher apkMatcher = APK_NAME.matcher(assetName);
        if (!apkMatcher.matches() || !versionName.equals(apkMatcher.group(1))) {
            throw new IllegalArgumentException("APK filename does not match the release version.");
        }
        String url = required(selected, "browser_download_url", 2048);
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("APK download URL is invalid.", exception);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || !("github.com".equalsIgnoreCase(uri.getHost())
                    || "release-assets.githubusercontent.com".equalsIgnoreCase(uri.getHost()))
                || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("APK download URL is outside the GitHub HTTPS allowlist.");
        }
        String digest = required(selected, "digest", 80);
        if (!digest.matches("sha256:[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("GitHub release asset has no valid SHA-256 digest.");
        }
        long bytes = selected.optLong("size", -1);
        if (bytes < 1 || bytes > 150L * 1024L * 1024L) {
            throw new IllegalArgumentException("APK asset size is missing or exceeds the updater limit.");
        }
        return new GitHubBrowserUpdateRelease(tag, versionName, versionCode,
                body, url, digest.substring("sha256:".length()).toLowerCase(Locale.ROOT), bytes);
    }

    private static String required(JSONObject object, String key, int max) throws JSONException {
        String value = object.optString(key, "").trim();
        if (value.isEmpty() || value.length() > max) {
            throw new IllegalArgumentException("Missing or invalid release field: " + key);
        }
        return value;
    }

    public String getTagName() { return tagName; }
    public String getVersionName() { return versionName; }
    public long getVersionCode() { return versionCode; }
    public String getReleaseNotes() { return releaseNotes; }
    public String getDownloadUrl() { return downloadUrl; }
    public String getSha256() { return sha256; }
    public long getAssetBytes() { return assetBytes; }
}
