package com.extenza.browser.plugins;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;

/** Resolves public GitHub repositories/releases to a validated EXTENZA plugin ZIP. */
final class GitHubReleasePackageDownloader {
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;
    private static final long MAX_RESPONSE_BYTES = PluginPackageValidator.MAX_ARCHIVE_BYTES;

    private GitHubReleasePackageDownloader() { }

    static File download(String rawLink, File cacheDirectory) throws IOException {
        String checkedLink = rawLink == null ? "" : rawLink.trim();
        GitHubHttpsRedirectPolicy.requireTrusted(checkedLink);
        Uri uri = Uri.parse(checkedLink);
        if (!"github.com".equalsIgnoreCase(uri.getHost())) {
            throw new IOException("Use a public https://github.com/owner/repository link");
        }
        String[] parts = uri.getPathSegments().toArray(new String[0]);
        if (parts.length < 2) throw new IOException("GitHub repository link is incomplete");
        String owner = parts[0];
        String repository = parts[1].replaceAll("\\.git$", "");
        if (!owner.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}")
                || !repository.matches("[A-Za-z0-9_.-]{1,100}")
                || repository.equals(".") || repository.equals("..")) {
            throw new IOException("GitHub repository address is invalid");
        }
        String apiRoot = "https://api.github.com/repos/" + owner + "/" + repository;
        if (parts.length >= 4 && "tree".equals(parts[2])) {
            StringBuilder selectedBranch = new StringBuilder();
            for (int index = 3; index < parts.length; index++) {
                if (selectedBranch.length() > 0) selectedBranch.append('/');
                selectedBranch.append(parts[index]);
            }
            return downloadRepositorySource(apiRoot, cacheDirectory, selectedBranch.toString());
        }
        String apiUrl = apiRoot + "/releases/latest";
        boolean allowRepositorySource = parts.length == 2
                || (parts.length == 4 && "releases".equals(parts[2])
                    && "latest".equals(parts[3]));
        if (parts.length >= 4 && "releases".equals(parts[2]) && "tag".equals(parts[3])) {
            if (parts.length < 5) throw new IOException("Release tag is missing");
            allowRepositorySource = false;
            apiUrl = apiRoot + "/releases/tags/" + encodePath(parts[4]);
        } else if (parts.length >= 5 && "releases".equals(parts[2])
                && "download".equals(parts[3])) {
            return downloadAsset(checkedLink, cacheDirectory);
        }

        final JSONObject release;
        try {
            release = new JSONObject(readText(apiUrl));
        } catch (IOException exception) {
            if (allowRepositorySource) return downloadRepositorySource(apiRoot, cacheDirectory);
            throw exception;
        } catch (org.json.JSONException exception) {
            throw new IOException("GitHub returned an invalid release response", exception);
        }
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null || assets.length() == 0) {
            if (allowRepositorySource) return downloadRepositorySource(apiRoot, cacheDirectory);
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
            if (allowRepositorySource) return downloadRepositorySource(apiRoot, cacheDirectory);
            throw new IOException("No .zip plugin package found in this GitHub release");
        } else {
            throw new IOException("This release contains multiple ZIP assets; name the signed package with 'plugin' or keep only one ZIP");
        }
        return downloadAsset(assetUrl, cacheDirectory);
    }

    /**
     * Builds an EXTENZA ZIP directly from manifest.json and its inventoried files
     * on the repository's default branch. GitHub source archives are never
     * trusted as packages; every fetched file must match the manifest inventory.
     */
    private static File downloadRepositorySource(String apiRoot, File cacheDirectory)
            throws IOException {
        return downloadRepositorySource(apiRoot, cacheDirectory, null);
    }

    private static File downloadRepositorySource(String apiRoot, File cacheDirectory,
            String requestedBranch) throws IOException {
        final JSONObject repository;
        try {
            repository = new JSONObject(readText(apiRoot));
        } catch (org.json.JSONException exception) {
            throw new IOException("GitHub repository metadata is invalid", exception);
        }
        String branch = requestedBranch == null || requestedBranch.isEmpty()
                ? repository.optString("default_branch", "") : requestedBranch;
        if (branch.isEmpty() || branch.length() > 200) {
            throw new IOException("GitHub repository has no supported default branch");
        }

        final byte[] manifestBytes;
        final JSONObject manifest;
        try {
            JSONObject manifestResponse = new JSONObject(readText(
                    apiRoot + "/contents/manifest.json?ref=" + encodePath(branch), 2 * 1024 * 1024));
            if (!"file".equals(manifestResponse.optString("type", ""))
                    || !"base64".equals(manifestResponse.optString("encoding", ""))) {
                throw new IOException("Repository manifest is not a regular GitHub file");
            }
            manifestBytes = decodeContent(manifestResponse);
            if (manifestBytes.length < 1
                    || manifestBytes.length > PluginPackageValidator.MAX_MANIFEST_BYTES) {
                throw new IOException("Repository manifest exceeds the size limit");
            }
            manifest = new JSONObject(new String(manifestBytes, StandardCharsets.UTF_8));
        } catch (org.json.JSONException exception) {
            throw new IOException("Repository manifest is missing or invalid", exception);
        }

        JSONArray files = manifest.optJSONArray("files");
        if (files == null || files.length() < 1
                || files.length() >= PluginPackageValidator.MAX_ENTRIES) {
            throw new IOException("Repository manifest has no supported payload inventory");
        }
        Set<String> paths = new HashSet<>();
        long expanded = manifestBytes.length;
        File outputFile = File.createTempFile("extenza-github-source-plugin-", ".zip", cacheDirectory);
        try (FileOutputStream raw = new FileOutputStream(outputFile);
             ZipOutputStream zip = new ZipOutputStream(raw)) {
            putZipEntry(zip, "manifest.json", manifestBytes);
            for (int index = 0; index < files.length(); index++) {
                JSONObject record = files.optJSONObject(index);
                if (record == null) throw new IOException("Repository file inventory is invalid");
                String path = record.optString("path", "");
                long declaredSize = record.optLong("size", -1);
                String expectedHash = record.optString("sha256", "");
                if (!safePayloadPath(path) || !paths.add(path.toLowerCase(java.util.Locale.ROOT))
                        || declaredSize < 0 || declaredSize > 1024L * 1024L
                        || !expectedHash.matches("[0-9a-f]{64}")) {
                    throw new IOException("Repository file inventory contains an unsafe or oversized entry");
                }
                JSONObject fileResponse;
                try {
                    fileResponse = new JSONObject(readText(apiRoot + "/contents/" + path
                            + "?ref=" + encodePath(branch), 2 * 1024 * 1024));
                } catch (org.json.JSONException exception) {
                    throw new IOException("GitHub returned invalid file metadata for " + path, exception);
                }
                if (!"file".equals(fileResponse.optString("type", ""))
                        || !"base64".equals(fileResponse.optString("encoding", ""))) {
                    throw new IOException("Repository payload is not a regular supported file: " + path);
                }
                byte[] payload = decodeContent(fileResponse);
                if (payload.length != declaredSize || !sha256(payload).equals(expectedHash)) {
                    throw new IOException("Repository payload does not match manifest inventory: " + path);
                }
                expanded += payload.length;
                if (expanded > PluginPackageValidator.MAX_TOTAL_EXPANDED_BYTES) {
                    throw new IOException("Repository plugin exceeds the expanded package limit");
                }
                putZipEntry(zip, path, payload);
            }
            zip.finish();
            zip.flush();
            raw.getFD().sync();
        } catch (IOException | RuntimeException exception) {
            outputFile.delete();
            if (exception instanceof IOException) throw (IOException) exception;
            throw new IOException("Could not assemble repository plugin package", exception);
        }
        if (outputFile.length() < 1
                || outputFile.length() > PluginPackageValidator.MAX_ARCHIVE_BYTES) {
            outputFile.delete();
            throw new IOException("Assembled plugin package exceeds the compressed size limit");
        }
        return outputFile;
    }

    private static boolean safePayloadPath(String path) {
        if (path == null || !path.startsWith("plugin/") || path.length() > 240
                || path.contains("\\") || path.contains(":")) return false;
        String[] segments = path.split("/", -1);
        if (segments.length < 2 || segments.length > 8) return false;
        for (String segment : segments) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")
                    || !segment.matches("[A-Za-z0-9._-]+")) return false;
        }
        return true;
    }

    private static byte[] decodeContent(JSONObject response) throws IOException {
        String content = response.optString("content", "");
        try {
            return Base64.getMimeDecoder().decode(content);
        } catch (IllegalArgumentException exception) {
            throw new IOException("GitHub file content is not valid base64", exception);
        }
    }

    private static void putZipEntry(ZipOutputStream zip, String path, byte[] bytes)
            throws IOException {
        ZipEntry entry = new ZipEntry(path);
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String sha256(byte[] bytes) throws IOException {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder value = new StringBuilder(64);
            for (byte item : hash) {
                value.append(Character.forDigit((item >>> 4) & 15, 16));
                value.append(Character.forDigit(item & 15, 16));
            }
            return value.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 is unavailable", exception);
        }
    }

    private static String encodePath(String value) throws IOException {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20");
    }

    private static String readText(String address) throws IOException {
        return readText(address, 1024 * 1024);
    }

    private static String readText(String address, int responseLimit) throws IOException {
        HttpURLConnection connection = openFollowingTrustedRedirects(address, "application/vnd.github+json");
        try {
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException(status == 404
                        ? "GitHub release not found (private repositories are not supported yet)"
                        : "GitHub returned HTTP " + status);
            }
            try (InputStream input = connection.getInputStream()) {
                byte[] data = readLimited(input, responseLimit);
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
