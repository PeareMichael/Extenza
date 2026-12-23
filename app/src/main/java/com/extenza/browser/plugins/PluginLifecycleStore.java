package com.extenza.browser.plugins;

import java.io.IOException;

/** Authenticated user-controlled enablement state, separate from immutable package records. */
public interface PluginLifecycleStore {
    LifecycleRecord find(String pluginId, String pluginVersion,
                         String publisherFingerprint, String archiveSha256) throws IOException;

    void setEnabled(String pluginId, String pluginVersion, String publisherFingerprint,
                    String archiveSha256, boolean enabled, long changedAtEpochMillis)
            throws IOException;

    void remove(String pluginId, String pluginVersion) throws IOException;

    void removeAllForPlugin(String pluginId) throws IOException;
    void disableAllForPublisher(String publisherFingerprint, long changedAtEpochMillis)
            throws IOException;

    final class LifecycleRecord {
        private final String pluginId, pluginVersion, publisherFingerprint, archiveSha256;
        private final boolean enabled;
        private final long changedAtEpochMillis;

        public LifecycleRecord(String pluginId, String pluginVersion,
                String publisherFingerprint, String archiveSha256,
                boolean enabled, long changedAtEpochMillis) {
            this.pluginId = pluginId;
            this.pluginVersion = pluginVersion;
            this.publisherFingerprint = publisherFingerprint;
            this.archiveSha256 = archiveSha256;
            this.enabled = enabled;
            this.changedAtEpochMillis = changedAtEpochMillis;
        }
        public String getPluginId() { return pluginId; }
        public String getPluginVersion() { return pluginVersion; }
        public String getPublisherFingerprint() { return publisherFingerprint; }
        public String getArchiveSha256() { return archiveSha256; }
        public boolean isEnabled() { return enabled; }
        public long getChangedAtEpochMillis() { return changedAtEpochMillis; }
    }
}
