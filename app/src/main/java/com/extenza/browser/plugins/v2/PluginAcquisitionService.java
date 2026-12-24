package com.extenza.browser.plugins.v2;

import java.io.File;
import java.io.IOException;

/**
 * Coordinates GitHub link classification, official release resolution and
 * digest-checked download. A returned package is NOT yet trusted or installable:
 * archive validation and publisher signature verification are separate gates.
 */
public final class PluginAcquisitionService {
    private final GitHubPluginReleaseResolver resolver;
    private final PluginDownloadService downloader;

    public PluginAcquisitionService() {
        this(new GitHubPluginReleaseResolver(), new PluginDownloadService());
    }

    PluginAcquisitionService(GitHubPluginReleaseResolver resolver,
            PluginDownloadService downloader) {
        if (resolver == null || downloader == null) {
            throw new IllegalArgumentException("Plugin acquisition dependencies are required.");
        }
        this.resolver = resolver;
        this.downloader = downloader;
    }

    public DownloadedPackage downloadFromGitHubLink(String rawLink,
            File privateStagingDirectory,
            PluginDownloadService.ProgressListener progress) throws IOException {
        final PluginSourceLink source;
        try {
            source = PluginSourceLink.parse(rawLink);
        } catch (IllegalArgumentException exception) {
            throw new IOException(exception.getMessage(), exception);
        }
        GitHubPluginReleaseResolver.ResolvedAsset asset = resolver.resolve(source);
        File file = downloader.download(asset.getSource(), asset.getSha256(),
                privateStagingDirectory, progress);
        if (file.length() != asset.getSizeBytes()) {
            if (!file.delete()) file.deleteOnExit();
            throw new IOException("Downloaded plugin size does not match GitHub release metadata.");
        }
        return new DownloadedPackage(asset, file);
    }

    public static final class DownloadedPackage {
        private final GitHubPluginReleaseResolver.ResolvedAsset releaseAsset;
        private final File file;

        private DownloadedPackage(GitHubPluginReleaseResolver.ResolvedAsset asset, File file) {
            this.releaseAsset = asset;
            this.file = file;
        }

        public GitHubPluginReleaseResolver.ResolvedAsset getReleaseAsset() {
            return releaseAsset;
        }

        public File getFile() { return file; }

        /** The transport digest passed; publisher trust and package validation have not. */
        public boolean isSha256Verified() { return true; }

        public boolean isInstallable() { return false; }

        public void discard() {
            if (file.exists() && !file.delete()) file.deleteOnExit();
        }
    }
}
