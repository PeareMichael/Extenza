package com.extenza.browser.plugins.v2;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * App-private persistence for publisher keys accepted by an explicit local
 * user decision. Registry/package data must never call the trust methods.
 */
public final class PluginPublisherTrustStore {
    private static final String PREFS = "extenza_plugin_publisher_trust_v1";
    private static final String PREFIX = "publisher.";
    private static final String REVOKED_PREFIX = "revoked.";

    private PluginPublisherTrustStore() { }

    /**
     * Persists a key only after the caller has shown the fingerprint and
     * received explicit user approval. Refuses silent key replacement.
     */
    public static synchronized boolean trustAfterExplicitApproval(
            Context context, TrustedPublisherKey key) {
        if (context == null || key == null) throw new IllegalArgumentException("Context and key required.");
        SharedPreferences preferences = preferences(context);
        String storageKey = storageKey(key.getPublisherId());
        if (preferences.getString(revokedStorageKey(key.getPublisherId()), null) != null) {
            return false;
        }
        String existing = preferences.getString(storageKey, null);
        if (existing != null) {
            TrustedPublisherKey prior = decode(key.getPublisherId(), existing);
            if (prior.getFingerprint().equals(key.getFingerprint())) return true;
            return false;
        }
        return preferences.edit().putString(storageKey, encode(key)).commit();
    }

    /** Replaces a publisher key only after a separate explicit re-trust decision. */
    public static synchronized boolean replaceAfterExplicitReTrust(
            Context context, TrustedPublisherKey replacement) {
        if (context == null || replacement == null) {
            throw new IllegalArgumentException("Context and replacement key required.");
        }
        SharedPreferences preferences = preferences(context);
        String storageKey = storageKey(replacement.getPublisherId());
        if (preferences.getString(storageKey, null) != null) return false;
        String tombstone = preferences.getString(
                revokedStorageKey(replacement.getPublisherId()), null);
        if (tombstone == null) return false;
        String[] fields = tombstone.split("\\n", -1);
        if (fields.length != 3 || !replacement.getPublisherId().equals(fields[0])
                || !replacement.getFingerprint().equals(fields[1])) return false;
        return preferences.edit()
                .putString(storageKey, encode(replacement))
                .remove(revokedStorageKey(replacement.getPublisherId()))
                .commit();
    }

    public static synchronized TrustedPublisherKey findTrustedPublisher(
            Context context, String publisherId) {
        if (context == null || publisherId == null || publisherId.trim().isEmpty()) return null;
        SharedPreferences preferences = preferences(context);
        if (preferences.getString(revokedStorageKey(publisherId), null) != null) return null;
        String encoded = preferences.getString(storageKey(publisherId), null);
        return encoded == null ? null : decode(publisherId, encoded);
    }

    public static synchronized boolean revokePublisher(Context context, String publisherId) {
        if (context == null || publisherId == null || publisherId.trim().isEmpty()) return false;
        SharedPreferences preferences = preferences(context);
        String storageKey = storageKey(publisherId);
        String active = preferences.getString(storageKey, null);
        if (active == null) return false;
        TrustedPublisherKey trusted = decode(publisherId, active);
        String tombstone = publisherId + "\n" + trusted.getFingerprint() + "\n"
                + System.currentTimeMillis();
        return preferences.edit().remove(storageKey)
                .putString(revokedStorageKey(publisherId), tombstone).commit();
    }

    /** True only when this exact publisher key has an explicit revocation tombstone. */
    public static synchronized boolean isPublisherKeyRevoked(
            Context context, String publisherId, String fingerprint) {
        if (context == null || publisherId == null || fingerprint == null) return false;
        String tombstone = preferences(context).getString(revokedStorageKey(publisherId), null);
        if (tombstone == null) return false;
        String[] fields = tombstone.split("\n", -1);
        return fields.length == 3 && publisherId.equals(fields[0])
                && fingerprint.equals(fields[1]);
    }

    public static synchronized List<TrustedPublisherKey> listTrustedPublishers(Context context) {
        if (context == null) throw new IllegalArgumentException("Context required.");
        List<TrustedPublisherKey> result = new ArrayList<>();
        for (Map.Entry<String, ?> entry : preferences(context).getAll().entrySet()) {
            if (!entry.getKey().startsWith(PREFIX) || !(entry.getValue() instanceof String)) continue;
            String value = (String) entry.getValue();
            int separator = value.indexOf('\n');
            if (separator <= 0) throw new IllegalStateException("Stored publisher trust record is malformed.");
            String publisherId = value.substring(0, separator);
            result.add(decode(publisherId, value));
        }
        return Collections.unmodifiableList(result);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String encode(TrustedPublisherKey key) {
        return key.getPublisherId() + "\n" + key.getFingerprint() + "\n"
                + Base64.encodeToString(key.getRawPublicKey(), Base64.NO_WRAP);
    }

    private static TrustedPublisherKey decode(String expectedPublisherId, String value) {
        try {
            String[] parts = value.split("\n", -1);
            if (parts.length != 3 || !expectedPublisherId.equals(parts[0])) {
                throw new IllegalStateException("Stored publisher trust record is malformed.");
            }
            byte[] rawKey = Base64.decode(parts[2], Base64.DEFAULT);
            return TrustedPublisherKey.restorePreviouslyApproved(parts[0], rawKey, parts[1]);
        } catch (RuntimeException exception) {
            throw new IllegalStateException("Stored publisher trust record is invalid.", exception);
        }
    }

    private static String revokedStorageKey(String publisherId) {
        return REVOKED_PREFIX + storageKey(publisherId).substring(PREFIX.length());
    }

    private static String storageKey(String publisherId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(publisherId.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(PREFIX);
            for (byte value : digest) result.append(String.format(java.util.Locale.ROOT,
                    "%02x", value & 0xff));
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
