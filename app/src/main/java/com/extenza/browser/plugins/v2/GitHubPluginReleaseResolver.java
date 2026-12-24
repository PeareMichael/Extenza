package com.extenza.browser.plugins.v2;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Resolves a user-selected GitHub repository/release/asset link to one
 * published .extplugin release asset with a SHA-256 digest from GitHub's
 * release asset metadata. Digest verification is not publisher authentication.
 */
public final class GitHubPluginReleaseResolver {
    private static final String API = "https://api.github.com";
    private static final int MAX_METADATA_BYTES = 1024 * 1024;
    private static final int TIMEOUT_MS = 15000;

    public ResolvedAsset resolve(PluginSourceLink source) throws IOException {
        if (source == null) throw new IOException("GitHub plugin source is missing.");
        String endpoint;
        if (source.getKind() == PluginSourceLink.Kind.REPOSITORY) {
            endpoint = API + "/repos/" + source.getOwner() + "/"
                    + source.getRepository() + "/releases/latest";
        } else {
            String tag = source.getTag();
            try {
                tag = URLEncoder.encode(tag, "UTF-8").replace("+", "%20");
            } catch (java.io.UnsupportedEncodingException impossible) {
                throw new IOException("Could not encode release tag.", impossible);
            }
            endpoint = API + "/repos/" + source.getOwner() + "/"
                    + source.getRepository() + "/releases/tags/" + tag;
        }

        JSONObject release = fetchRelease(endpoint);
        if (release.optBoolean("draft", true)) {
            throw new IOException("Draft GitHub releases cannot be installed.");
        }
        if (release.optBoolean("prerelease", true)) {
            throw new IOException("Pre-release plugin versions are not accepted by default.");
        }
        String tagName = release.optString("tag_name", "");
        if (tagName.isEmpty()) throw new IOException("GitHub release has no tag.");
        if (source.getKind() != PluginSourceLink.Kind.REPOSITORY
                && !source.getTag().equals(tagName)) {
            throw new IOException("GitHub release tag does not match the supplied link.");
        }
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) throw new IOException("GitHub release has no assets.");

        String requiredFilename = null;
        if (source.getKind() == PluginSourceLink.Kind.RELEASE_ASSET) {
            String path = source.getUri().getPath();
            requiredFilename = path.substring(path.lastIndexOf('/') + 1);
        }

        JSONObject selected = null;
        int matches = 0;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "");
            if (!name.endsWith(".extplugin")) continue;
            if (requiredFilename != null && !requiredFilename.equals(name)) continue;
            selected = asset;
            matches++;
        }
        if (matches != 1 || selected == null) {
            throw new IOException(matches == 0
                    ? "No matching .extplugin asset exists in this GitHub release."
                    : "The release contains multiple matching plugin assets; refusing ambiguity.");
        }

        String assetUrl = selected.optString("browser_download_url", "");
        String digest = selected.optString("digest", "");
        long size = selected.optLong("size", -1);
        if (!digest.matches("(?i)sha256:[0-9a-f]{64}")) {
            throw new IOException("GitHub release asset has no supported SHA-256 digest.");
        }
        if (size < 1 || size > PluginDownloadService.MAX_PACKAGE_BYTES) {
            throw new IOException("Plugin asset size is missing or exceeds the 50 MiB limit.");
        }
        PluginSourceLink assetLink;
        try {
            assetLink = PluginSourceLink.parse(assetUrl);
        } catch (IllegalArgumentException exception) {
            throw new IOException("GitHub returned an unsupported plugin asset URL.", exception);
        }
        if (assetLink.getKind() != PluginSourceLink.Kind.RELEASE_ASSET
                || !source.getOwner().equalsIgnoreCase(assetLink.getOwner())
                || !source.getRepository().equalsIgnoreCase(assetLink.getRepository())) {
            throw new IOException("Resolved asset does not belong to the selected GitHub repository.");
        }
        if (!tagName.equals(assetLink.getTag())) {
            throw new IOException("Resolved asset tag does not match the release metadata.");
        }
        return new ResolvedAsset(assetLink, nameOf(selected), digest.substring(7).toLowerCase(),
                size, tagName, release.optString("name", tagName),
                release.optString("body", ""));
    }

    private JSONObject fetchRelease(String endpoint) throws IOException {
        HttpsURLConnection connection = null;
        try {
            URL url = new URL(endpoint);
            connection = (HttpsURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            connection.setRequestProperty("User-Agent", "EXTENZA-Plugin-Manager");
            int status = connection.getResponseCode();
            if (status == 404) throw new IOException("No published GitHub release was found.");
            if (status != HttpsURLConnection.HTTP_OK) {
                throw new IOException("GitHub release lookup failed (HTTP " + status + ").");
            }
            long length = connection.getContentLengthLong();
            if (length > MAX_METADATA_BYTES) throw new IOException("GitHub release metadata is too large.");
            byte[] bytes;
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > MAX_METADATA_BYTES) {
                        throw new IOException("GitHub release metadata is too large.");
                    }
                    output.write(buffer, 0, count);
                }
                bytes = output.toByteArray();
            }
            try {
                return new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            } catch (JSONException exception) {
                throw new IOException("GitHub returned malformed release metadata.", exception);
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String nameOf(JSONObject asset) throws IOException {
        String name = asset.optString("name", "");
        if (name.isEmpty() || name.length() > 180) throw new IOException("Invalid plugin asset name.");
        return name;
    }

    public static final class ResolvedAsset {
        private final PluginSourceLink source;
        private final String filename, sha256, releaseTag, releaseName, releaseNotes;
        private final long sizeBytes;

        private ResolvedAsset(PluginSourceLink source, String filename, String sha256,
                long sizeBytes, String releaseTag, String releaseName, String releaseNotes) {
            this.source = source; this.filename = filename; this.sha256 = sha256;
            this.sizeBytes = sizeBytes; this.releaseTag = releaseTag;
            this.releaseName = releaseName; this.releaseNotes = releaseNotes;
        }
        public PluginSourceLink getSource() { return source; }
        public String getFilename() { return filename; }
        public String getSha256() { return sha256; }
        public long getSizeBytes() { return sizeBytes; }
        public String getReleaseTag() { return releaseTag; }
        public String getReleaseName() { return releaseName; }
        public String getReleaseNotes() { return releaseNotes; }
    }
}
