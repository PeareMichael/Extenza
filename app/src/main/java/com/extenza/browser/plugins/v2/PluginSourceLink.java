package com.extenza.browser.plugins.v2;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Strict parser for GitHub plugin source links.
 *
 * This class only classifies a user-supplied source. It does not download,
 * resolve GitHub API metadata, or establish publisher trust.
 */
public final class PluginSourceLink {
    public enum Kind { REPOSITORY, RELEASE, RELEASE_ASSET }

    private static final String GITHUB = "github.com";
    private static final String[] REDIRECT_HOSTS = {
            "release-assets.githubusercontent.com",
            "objects.githubusercontent.com",
            "github-releases.githubusercontent.com"
    };

    private final Kind kind;
    private final String owner;
    private final String repository;
    private final String tag;
    private final URI uri;

    private PluginSourceLink(Kind kind, String owner, String repository,
            String tag, URI uri) {
        this.kind = kind;
        this.owner = owner;
        this.repository = repository;
        this.tag = tag;
        this.uri = uri;
    }

    public static PluginSourceLink parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter a GitHub plugin link.");
        }
        final URI uri;
        try {
            uri = new URI(raw.trim());
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("The link is not a valid URL.", exception);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Only clean HTTPS GitHub links are accepted.");
        }
        if (!GITHUB.equalsIgnoreCase(uri.getHost())) {
            throw new IllegalArgumentException("Start with a GitHub repository, release, or asset link.");
        }
        String path = uri.getPath();
        if (path == null || path.length() > 2048 || path.contains("\\\\")) {
            throw new IllegalArgumentException("The GitHub link path is invalid.");
        }
        String[] parts = path.split("/");
        if (parts.length < 3 || !parts[0].isEmpty()) {
            throw new IllegalArgumentException("Use a GitHub repository or release link.");
        }
        String owner = segment(parts[1]);
        String repository = segment(parts[2]);
        if (owner == null || repository == null
                || !owner.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?")
                || !repository.matches("[A-Za-z0-9_.-]{1,100}")) {
            throw new IllegalArgumentException("The GitHub owner or repository is invalid.");
        }
        if (parts.length == 3 || (parts.length == 4 && "releases".equals(parts[3]))) {
            return new PluginSourceLink(Kind.REPOSITORY, owner, repository, null, uri);
        }
        if (parts.length == 6 && "releases".equals(parts[3])
                && "tag".equals(parts[4])) {
            String tag = segment(parts[5]);
            if (tag == null) throw new IllegalArgumentException("Release tag is invalid.");
            return new PluginSourceLink(Kind.RELEASE, owner, repository, tag, uri);
        }
        if (parts.length >= 7 && "releases".equals(parts[3])
                && "download".equals(parts[4])) {
            String tag = segment(parts[5]);
            String asset = segment(parts[6]);
            if (tag == null || asset == null || !asset.endsWith(".extplugin")) {
                throw new IllegalArgumentException("Direct links must point to a .extplugin release asset.");
            }
            if (parts.length != 7) {
                throw new IllegalArgumentException("Unexpected path components in release asset link.");
            }
            return new PluginSourceLink(Kind.RELEASE_ASSET, owner, repository, tag, uri);
        }
        throw new IllegalArgumentException("Unsupported GitHub link. Use a repository, release, or .extplugin asset URL.");
    }

    private static String segment(String value) {
        if (value == null || value.isEmpty() || ".".equals(value) || "..".equals(value)
                || value.indexOf('%') >= 0 || value.indexOf('\\') >= 0) return null;
        return value;
    }

    /** Redirect targets permitted only after an HTTPS GitHub release-asset request. */
    public static boolean isAllowedAssetRedirect(String rawUrl) {
        if (rawUrl == null) return false;
        try {
            URI target = new URI(rawUrl);
            if (!"https".equalsIgnoreCase(target.getScheme())
                    || target.getHost() == null || target.getUserInfo() != null
                    || (target.getPort() != -1 && target.getPort() != 443)) return false;
            String host = target.getHost().toLowerCase(Locale.ROOT);
            if (GITHUB.equals(host)) return target.getPath() != null
                    && target.getPath().contains("/releases/download/");
            for (String allowed : REDIRECT_HOSTS) if (allowed.equals(host)) return true;
            return false;
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    public Kind getKind() { return kind; }
    public String getOwner() { return owner; }
    public String getRepository() { return repository; }
    public String getTag() { return tag; }
    public URI getUri() { return uri; }
}
