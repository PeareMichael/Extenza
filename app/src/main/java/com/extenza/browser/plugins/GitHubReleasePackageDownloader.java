package com.extenza.browser.plugins;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;

/** Resolves public GitHub repository/release links to a signed EXTENZA plugin ZIP. */
final class GitHubReleasePackageDownloader {
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;
    private static final long MAX_RESPONSE_BYTES = PluginPackageValidator.MAX_ARCHIVE_BYTES;

    private GitHubReleasePackageDownloader() { }

    static File download(String rawLink, File cacheDirectory) throws IOException {
        Uri uri = Uri.parse(rawLink.trim());
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || !"github.com".equalsIgnoreCase(uri.getHost())) {
            throw new IOException("Use a public https://github.com/owner/repository release link");
        }
        String[] parts = uri.getPathSegments().toArray(new String[0]);
        if (parts.length < 2) throw new IOException("GitHub repository link is incomplete");
        String owner = parts[0];
        String repository = parts[1].replaceAll("\\.git$", "");
        String apiUrl = "https://api.github.com/repos/" + owner + "/" + repository + "/releases/latest";
        if (parts.length >= 4 && "releases".equals(parts[2]) && "tag".equals(parts[3])) {
            if (parts.length < 5) throw new IOException("Release tag is missing");
            apiUrl = "https://api.github.com/repos/" + owner + "/" + repository
                    + "/releases/tags/" + encodePath(parts[4]);
        } else if (parts.length >= 3 && "releases".equals(parts[2])
                && parts.length >= 5 && "download".equals(parts[3])) {
            return downloadAsset(rawLink, cacheDirectory);
        }

        final JSONObject release;
        try {
            release = new JSONObject(readText(apiUrl));
        } catch (org.json.JSONException exception) {
            throw new IOException("GitHub returned an invalid release response", exception);
        }
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null || assets.length() == 0) {
            throw new IOException("This GitHub release has no downloadable plugin assets");
        }
        List<String> pluginArchives = new ArrayList<>();
        List<String> zipArchives = new ArrayList<>();
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset == null) continue;
            String name = asset.optString("name", "");
            String candidate = asset.optString("browser_download_url", "");
            if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")
                    || !candidate.startsWith("https://github.com/")) {
                continue;
            }
            zipArchives.add(candidate);
            if (name.toLowerCase(java.util.Locale.ROOT).contains("plugin")) {
                pluginArchives.add(candidate);
            }
        }

        // Prefer an explicitly named plugin package. Never silently select an
        // arbitrary ZIP when a release contains multiple unrelated archives.
        final String assetUrl;
        if (pluginArchives.size() == 1) {
            assetUrl = pluginArchives.get(0);
        } else if (pluginArchives.size() > 1) {
            throw new IOException("This release contains multiple plugin ZIP assets; keep one unambiguous plugin package");
        } else if (zipArchives.size() == 1) {
            assetUrl = zipArchives.get(0);
        } else if (zipArchives.isEmpty()) {
            throw new IOException("No .zip plugin package found in this GitHub release");
        } else {
            throw new IOException("This release contains multiple ZIP assets; name the signed package with 'plugin' or keep only one ZIP");
        }
        return downloadAsset(assetUrl, cacheDirectory);
    }

    private static String encodePath(String value) throws IOException {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20");
    }

    private static String readText(String address) throws IOException {
        HttpURLConnection connection = openFollowingTrustedRedirects(address, "application/vnd.github+json");
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException(status == 404
                        ? "GitHub release not found (private repositories are not supported yet)"
                        : "GitHub returned HTTP " + status);
            }
            try (InputStream input = connection.getInputStream()) {
                byte[] data = readLimited(input, 1024 * 1024);
                return new String(data, StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static File downloadAsset(String address, File cacheDirectory) throws IOException {
        HttpURLConnection connection = openFollowingTrustedRedirects(address, "application/octet-stream");
        File outputFile = File.createTempFile("extenza-github-plugin-", ".zip", cacheDirectory);
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("GitHub plugin download failed (HTTP " + status + ")");
            }
            long declared = connection.getContentLengthLong();
            if (declared > MAX_RESPONSE_BYTES) {
                throw new IOException("Plugin package exceeds the 20 MiB compressed limit");
            }
            long total = 0;
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(outputFile)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_RESPONSE_BYTES) {
                        throw new IOException("Plugin package exceeds the 20 MiB compressed limit");
                    }
                    output.write(buffer, 0, count);
                }
                output.flush();
                output.getFD().sync();
            }
            if (total == 0) throw new IOException("GitHub returned an empty plugin package");
            return outputFile;
        } catch (IOException exception) {
            outputFile.delete();
            throw exception;
        } finally {
            connection.disconnect();
        }
    }

    /** Follow only a short chain of explicitly trusted HTTPS redirects. */
    private static HttpURLConnection openFollowingTrustedRedirects(
            String address, String accept) throws IOException {
        String next = address;
        for (int redirects = 0; redirects <= 5; redirects++) {
            GitHubHttpsRedirectPolicy.requireTrusted(next);
            HttpURLConnection connection = open(next, accept);
            connection.setInstanceFollowRedirects(false);
            final int status;
            try {
                status = connection.getResponseCode();
            } catch (IOException exception) {
                connection.disconnect();
                throw exception;
            }
            if (status == HttpURLConnection.HTTP_MOVED_PERM
                    || status == HttpURLConnection.HTTP_MOVED_TEMP
                    || status == HttpURLConnection.HTTP_SEE_OTHER
                    || status == 307 || status == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null || location.trim().isEmpty()) {
                    throw new IOException("GitHub redirect did not include a destination");
                }
                if (redirects == 5) {
                    throw new IOException("GitHub used too many redirects");
                }
                next = GitHubHttpsRedirectPolicy.resolveTrusted(next, location);
                continue;
            }
            return connection;
        }
        throw new IOException("GitHub used too many redirects");
    }

    private static HttpURLConnection open(String address, String accept) throws IOException {
        URL url = new URL(address);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("Only secure HTTPS GitHub links are supported");
        }
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setRequestProperty("User-Agent", "EXTENZA-Android-Browser");
        connection.setRequestProperty("Accept", accept);
        return connection;
    }

    private static byte[] readLimited(InputStream input, int limit) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > limit) throw new IOException("GitHub API response is too large");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }
}
