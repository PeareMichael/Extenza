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
        return preferences(context).edit()
                .putString(storageKey(replacement.getPublisherId()), encode(replacement))
                .commit();
    }

    public static synchronized TrustedPublisherKey findTrustedPublisher(
            Context context, String publisherId) {
        if (context == null || publisherId == null || publisherId.trim().isEmpty()) return null;
        String encoded = preferences(context).getString(storageKey(publisherId), null);
        return encoded == null ? null : decode(publisherId, encoded);
    }

    public static synchronized boolean revokePublisher(Context context, String publisherId) {
        if (context == null || publisherId == null || publisherId.trim().isEmpty()) return false;
        return preferences(context).edit().remove(storageKey(publisherId)).commit();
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
