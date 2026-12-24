package com.extenza.browser.plugins;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

/** Strict HTTPS destination policy for public GitHub release downloads. */
final class GitHubHttpsRedirectPolicy {
    private GitHubHttpsRedirectPolicy() { }

    static void requireTrusted(String value) throws IOException {
        final URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException exception) {
            throw new IOException("GitHub returned an invalid download URL", exception);
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(scheme) || host == null
                || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || uri.getRawFragment() != null
                || !isTrustedHost(host)) {
            throw new IOException("GitHub redirected the download to an untrusted address");
        }
    }

    static String resolveTrusted(String current, String location) throws IOException {
        try {
            URI base = new URI(current);
            URI destination = base.resolve(new URI(location.trim()));
            String value = destination.toASCIIString();
            requireTrusted(value);
            return value;
        } catch (URISyntaxException exception) {
            throw new IOException("GitHub returned an invalid redirect destination", exception);
        }
    }

    private static boolean isTrustedHost(String hostValue) {
        String host = hostValue.toLowerCase(java.util.Locale.ROOT);
        return "github.com".equals(host)
                || "api.github.com".equals(host)
                || "release-assets.githubusercontent.com".equals(host)
                || "objects.githubusercontent.com".equals(host)
                || host.endsWith(".githubusercontent.com");
    }
}
