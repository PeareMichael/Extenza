package com.extenza.browser.plugins.v2;

import javax.net.ssl.HttpsURLConnection;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.UUID;

/**
 * Bounded HTTPS downloader for GitHub release plugin assets.
 *
 * The expected digest must come from an authenticated registry/release
 * metadata channel. This class does not establish publisher trust or verify
 * the detached publisher signature.
 */
public final class PluginDownloadService {
    public static final long MAX_PACKAGE_BYTES = 50L * 1024L * 1024L;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 20000;
    private static final int MAX_REDIRECTS = 5;
    private static final int BUFFER_SIZE = 16 * 1024;

    public interface ProgressListener {
        void onProgress(long downloadedBytes, long totalBytes);
    }

    public File download(PluginSourceLink source, String expectedSha256,
            File privateStagingDirectory, ProgressListener listener) throws IOException {
        if (source == null || source.getKind() != PluginSourceLink.Kind.RELEASE_ASSET) {
            throw new IOException("Choose a direct GitHub .extplugin release asset link.");
        }
        if (!isSha256(expectedSha256)) {
            throw new IOException("A trusted SHA-256 digest is required before downloading.");
        }
        if (privateStagingDirectory == null) throw new IOException("Staging directory is unavailable.");
        if (!privateStagingDirectory.exists() && !privateStagingDirectory.mkdirs()) {
            throw new IOException("Could not create private plugin staging directory.");
        }
        File root = privateStagingDirectory.getCanonicalFile();
        if (!root.isDirectory() || !root.canWrite()) {
            throw new IOException("Plugin staging location is not a writable directory.");
        }

        File output = new File(root, "plugin-" + UUID.randomUUID() + ".part");
        if (!output.createNewFile()) throw new IOException("Could not reserve a staging file.");
        boolean complete = false;
        try {
            URL current = source.getUri().toURL();
            long downloaded = 0;
            MessageDigest digest = sha256();
            HttpsURLConnection connection = null;
            try {
                for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
                    if (!"https".equalsIgnoreCase(current.getProtocol())
                            || current.getUserInfo() != null
                            || !PluginSourceLink.isAllowedAssetRedirect(current.toString())) {
                        throw new IOException("GitHub asset redirect target is not allowed.");
                    }
                    connection = (HttpsURLConnection) current.openConnection();
                    connection.setInstanceFollowRedirects(false);
                    connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    connection.setReadTimeout(READ_TIMEOUT_MS);
                    connection.setRequestMethod("GET");
                    connection.setRequestProperty("Accept", "application/octet-stream");
                    connection.setRequestProperty("User-Agent", "EXTENZA-Plugin-Manager");
                    int status = connection.getResponseCode();
                    if (status == HttpsURLConnection.HTTP_MOVED_PERM
                            || status == HttpsURLConnection.HTTP_MOVED_TEMP
                            || status == 303 || status == 307 || status == 308) {
                        String location = connection.getHeaderField("Location");
                        connection.disconnect();
                        connection = null;
                        if (location == null || redirects == MAX_REDIRECTS) {
                            throw new IOException("GitHub asset redirect limit exceeded.");
                        }
                        current = current.toURI().resolve(location).toURL();
                        continue;
                    }
                    if (status != HttpsURLConnection.HTTP_OK) {
                        throw new IOException("GitHub asset download failed (HTTP " + status + ").");
                    }
                    long total = connection.getContentLengthLong();
                    if (total > MAX_PACKAGE_BYTES) {
                        throw new IOException("Plugin package exceeds the 50 MiB limit.");
                    }
                    try (InputStream input = connection.getInputStream();
                         FileOutputStream file = new FileOutputStream(output, false)) {
                        byte[] buffer = new byte[BUFFER_SIZE];
                        int count;
                        while ((count = input.read(buffer)) != -1) {
                            downloaded += count;
                            if (downloaded > MAX_PACKAGE_BYTES) {
                                throw new IOException("Plugin package exceeds the 50 MiB limit.");
                            }
                            digest.update(buffer, 0, count);
                            file.write(buffer, 0, count);
                            if (listener != null) listener.onProgress(downloaded, total);
                        }
                        file.getFD().sync();
                    }
                    String actual = toHex(digest.digest());
                    if (!actual.equalsIgnoreCase(expectedSha256)) {
                        throw new IOException("Plugin SHA-256 verification failed.");
                    }
                    complete = true;
                    return output;
                }
                throw new IOException("GitHub asset redirect limit exceeded.");
            } finally {
                if (connection != null) connection.disconnect();
            }
        } finally {
            if (!complete && output.exists() && !output.delete()) {
                output.deleteOnExit();
            }
        }
    }

    private static boolean isSha256(String value) {
        return value != null && value.matches("(?i)[0-9a-f]{64}");
    }

    private static MessageDigest sha256() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 is unavailable on this device.", exception);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }
}
