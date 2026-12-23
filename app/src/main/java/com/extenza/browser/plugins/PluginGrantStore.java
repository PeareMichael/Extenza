package com.extenza.browser.plugins;

/**
 * Host-private grant persistence contract.
 *
 * Implementations must be integrity-protected and fail closed. find() is
 * called for every protected operation; the broker does not cache grants.
 */
public interface PluginGrantStore {
    PluginGrant find(String pluginId, String pluginVersion,
                     String capabilityId, int capabilityVersion) throws Exception;

    void save(PluginGrant grant) throws Exception;

    void revoke(String pluginId, String pluginVersion,
                String capabilityId, int capabilityVersion) throws Exception;
}
