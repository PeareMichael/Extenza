package com.extenza.browser;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * GitHub Releases updater for the EXTENZA browser APK.
 *
 * Release contract: every stable release must contain exactly one
 * extenza-update.json asset and one APK asset named by that metadata.
 * The metadata asset itself must expose GitHub's SHA-256 digest. APK digest,
 * package ID, versionCode and versionName are checked before installer handoff.
 * This class never signs an APK or attempts a silent install.
 */
public final class BrowserUpdateService {
    private static final String RELEASE_API =
            "https://api.github.com/repos/PeareMichael/Extenza/releases/latest";
    private static final int MAX_METADATA_BYTES = 64 * 1024;
    private static final long MAX_APK_BYTES = 150L * 1024L * 1024L;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 30000;

    public UpdateCandidate checkAndDownload(Context context, File stagingDirectory)
            throws IOException {
        if (context == null || stagingDirectory == null) throw new IllegalArgumentException("Context and staging directory are required.");
        JSONObject release = new JSONObject(readHttps(RELEASE_API, MAX_METADATA_BYTES));
        if (release.optBoolean("draft", true) || release.optBoolean("prerelease", true)) {
            throw new IOException("Latest GitHub release is not a stable published release.");
        }
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) throw new IOException("Latest release has no assets.");
        JSONObject metadataAsset = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset != null && "extenza-update.json".equals(asset.optString("name"))) {
                if (metadataAsset != null) throw new IOException("Release contains ambiguous updater metadata.");
                metadataAsset = asset;
            }
        }
        if (metadataAsset == null) throw new IOException("Release is missing extenza-update.json.");
        String metadataDigest = digestFromAsset(metadataAsset);
        String metadataUrl = safeAssetUrl(metadataAsset.optString("browser_download_url"));
        byte[] metadataBytes = downloadBytes(metadataUrl, MAX_METADATA_BYTES);
        if (!sha256(metadataBytes).equals(metadataDigest)) {
            throw new IOException("Updater metadata SHA-256 does not match GitHub release metadata.");
        }

        JSONObject metadata;
        try { metadata = new JSONObject(new String(metadataBytes, java.nio.charset.StandardCharsets.UTF_8)); }
        catch (org.json.JSONException exception) { throw new IOException("Updater metadata is malformed.", exception); }
        if (metadata.length() != 5 || metadata.optInt("formatVersion", -1) != 1) {
            throw new IOException("Unsupported updater metadata schema.");
        }
        String packageName = metadata.optString("applicationId", "");
        String expectedPackage = context.getPackageName();
        if (!expectedPackage.equals(packageName)) {
            throw new IOException("This release targets a different application package (debug and release builds are separate).");
        }
        int versionCode = metadata.optInt("versionCode", -1);
        String versionName = metadata.optString("versionName", "");
        String apkName = metadata.optString("apkAssetName", "");
        String apkDigest = metadata.optString("apkSha256", "").toLowerCase(Locale.ROOT);
        if (versionCode < 1 || versionName.isEmpty() || versionName.length() > 64
                || apkName.isEmpty() || apkName.contains("/") || apkName.contains("\\")
                || !apkDigest.matches("[0-9a-f]{64}")) {
            throw new IOException("Updater metadata fields are invalid.");
        }
        PackageInfo installed = packageInfo(context.getPackageManager(), expectedPackage);
        long installedCode = Build.VERSION.SDK_INT >= 28
                ? installed.getLongVersionCode() : installed.versionCode;
        if (versionCode <= installedCode) throw new IOException("No newer browser version is available.");

        JSONObject apkAsset = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.optJSONObject(i);
            if (asset != null && apkName.equals(asset.optString("name"))) {
                if (apkAsset != null) throw new IOException("Release contains duplicate APK asset names.");
                apkAsset = asset;
            }
        }
        if (apkAsset == null) throw new IOException("The APK named in updater metadata is missing.");
        if (!apkDigest.equals(digestFromAsset(apkAsset))) {
            throw new IOException("APK digest in updater metadata disagrees with GitHub's asset digest.");
        }
        String apkUrl = safeAssetUrl(apkAsset.optString("browser_download_url"));
        if (!stagingDirectory.exists() && !stagingDirectory.mkdirs()) {
            throw new IOException("Cannot create private updater staging directory.");
        }
        File apk = File.createTempFile("extenza-update-", ".apk", stagingDirectory);
        boolean ready = false;
        try {
            downloadToFile(apkUrl, apk, MAX_APK_BYTES);
            if (!sha256(apk).equals(apkDigest)) throw new IOException("Downloaded APK SHA-256 verification failed.");
            verifyPackageAndSigner(context.getPackageManager(), expectedPackage, apk);
            ready = true;
            return new UpdateCandidate(apk, versionCode, versionName, apkDigest);
        } finally {
            if (!ready) apk.delete();
        }
    }

    /** Hands the verified APK to Android's package installer for user approval. */
    public void requestUserInstall(Context context, UpdateCandidate candidate) throws IOException {
        if (context == null || candidate == null || !candidate.apk.isFile()
                || !sha256(candidate.apk).equals(candidate.sha256)) {
            throw new IOException("Verified update file is missing or has changed.");
        }
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        int sessionId = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(sessionId);
             InputStream input = new FileInputStream(candidate.apk);
             java.io.OutputStream output = session.openWrite("extenza-update.apk", 0, candidate.apk.length())) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            session.fsync(output);
            Intent callback = new Intent(context, BrowserUpdateInstallReceiver.class);
            callback.setAction(BrowserUpdateInstallReceiver.ACTION_INSTALL_RESULT);
            PendingIntent pending = PendingIntent.getBroadcast(context, sessionId, callback,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            session.commit(pending.getIntentSender());
        } catch (Exception exception) {
            try { installer.abandonSession(sessionId); } catch (Exception ignored) { }
            if (exception instanceof IOException) throw (IOException) exception;
            throw new IOException("Could not hand the verified APK to Android's installer.", exception);
        }
    }

    private static PackageInfo packageInfo(PackageManager pm, String packageName) throws IOException {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                return pm.getPackageInfo(packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES));
            }
            return pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
        } catch (Exception exception) {
            throw new IOException("Installed browser package information is unavailable.", exception);
        }
    }

    private static void verifyPackageAndSigner(PackageManager pm, String expectedPackage, File apk)
            throws IOException {
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo installed = packageInfo(pm, expectedPackage);
        PackageInfo candidate = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (candidate == null || !expectedPackage.equals(candidate.packageName)) {
            throw new IOException("Downloaded APK package identity does not match the installed browser.");
        }
        Set<String> installedSigners = signerDigests(installed);
        Set<String> candidateSigners = signerDigests(candidate);
        if (installedSigners.isEmpty() || !installedSigners.equals(candidateSigners)) {
            throw new IOException("APK signing certificate does not match the installed browser; update blocked.");
        }
    }

    private static Set<String> signerDigests(PackageInfo info) throws IOException {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            SigningInfo signing = info.signingInfo;
            signatures = signing.hasMultipleSigners()
                    ? signing.getApkContentsSigners() : signing.getSigningCertificateHistory();
        } else {
            signatures = info.signatures;
        }
        Set<String> result = new HashSet<>();
        if (signatures != null) for (Signature signature : signatures) {
            result.add(sha256(signature.toByteArray()));
        }
        return result;
    }

    private static String digestFromAsset(JSONObject asset) throws IOException {
        String digest = asset.optString("digest", "");
        if (!digest.startsWith("sha256:")) throw new IOException("GitHub asset is missing a SHA-256 digest.");
        String value = digest.substring(7).toLowerCase(Locale.ROOT);
        if (!value.matches("[0-9a-f]{64}")) throw new IOException("GitHub asset digest is malformed.");
        return value;
    }

    private static String safeAssetUrl(String value) throws IOException {
        try {
            URL url = new URL(value);
            if (!"https".equalsIgnoreCase(url.getProtocol())
                    || !("github.com".equalsIgnoreCase(url.getHost())
                    || "release-assets.githubusercontent.com".equalsIgnoreCase(url.getHost())
                    || "objects.githubusercontent.com".equalsIgnoreCase(url.getHost()))) {
                throw new IOException("Release asset URL is outside the GitHub HTTPS allowlist.");
            }
            return url.toString();
        } catch (java.net.MalformedURLException exception) {
            throw new IOException("Release asset URL is invalid.", exception);
        }
    }

    private static String readHttps(String address, int limit) throws IOException {
        return new String(downloadBytes(address, limit), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static byte[] downloadBytes(String address, int limit) throws IOException {
        HttpURLConnection connection = openFollowingAllowedRedirects(address);
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (output.size() + read > limit) throw new IOException("Updater response exceeds its size limit.");
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } finally { connection.disconnect(); }
    }

    private static void downloadToFile(String address, File target, long limit) throws IOException {
        HttpURLConnection connection = openFollowingAllowedRedirects(address);
        try (InputStream input = connection.getInputStream();
             FileOutputStream output = new FileOutputStream(target, false)) {
            byte[] buffer = new byte[16384];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new IOException("APK exceeds the updater size limit.");
                output.write(buffer, 0, read);
            }
            output.flush();
            output.getFD().sync();
            if (total == 0) throw new IOException("Downloaded APK is empty.");
        } catch (IOException exception) {
            target.delete();
            throw exception;
        } finally { connection.disconnect(); }
    }

    private static HttpURLConnection openFollowingAllowedRedirects(String address) throws IOException {
        String current = address;
        for (int redirects = 0; redirects <= 5; redirects++) {
            URL url = new URL(current);
            String host = url.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equalsIgnoreCase(url.getProtocol())
                    || !("api.github.com".equals(host) || "github.com".equals(host)
                    || "release-assets.githubusercontent.com".equals(host)
                    || "objects.githubusercontent.com".equals(host))) {
                throw new IOException("Updater redirect left the GitHub HTTPS allowlist.");
            }
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "EXTENZA-Android-Updater");
            int status = connection.getResponseCode();
            if (status >= 300 && status <= 399) {
                String next = connection.getHeaderField("Location");
                connection.disconnect();
                if (next == null) throw new IOException("Updater redirect has no destination.");
                current = new URL(url, next).toString();
                continue;
            }
            if (status != HttpURLConnection.HTTP_OK) {
                connection.disconnect();
                throw new IOException("GitHub updater request failed with HTTP " + status + ".");
            }
            return connection;
        }
        throw new IOException("Too many updater redirects.");
    }

    private static String sha256(File file) throws IOException {
        try (InputStream input = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[16384];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            return hex(digest.digest());
        } catch (java.security.GeneralSecurityException exception) {
            throw new IOException("SHA-256 is unavailable.", exception);
        }
    }

    private static String sha256(byte[] bytes) throws IOException {
        try { return hex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.GeneralSecurityException exception) {
            throw new IOException("SHA-256 is unavailable.", exception);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    public static final class UpdateCandidate {
        private final File apk;
        private final int versionCode;
        private final String versionName;
        private final String sha256;
        UpdateCandidate(File apk, int versionCode, String versionName, String sha256) {
            this.apk = apk; this.versionCode = versionCode;
            this.versionName = versionName; this.sha256 = sha256;
        }
        public File getApk() { return apk; }
        public int getVersionCode() { return versionCode; }
        public String getVersionName() { return versionName; }
        public String getSha256() { return sha256; }
    }
}
