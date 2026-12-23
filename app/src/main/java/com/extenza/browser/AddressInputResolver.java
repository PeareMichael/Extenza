package com.extenza.browser;

import java.net.IDN;
import java.net.URI;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Resolves user-entered text into a safe HTTP(S) navigation or a search URL.
 * This class has no Android dependencies so its input policy can be unit tested.
 */
public final class AddressInputResolver {
    private static final String SEARCH_URL = "https://duckduckgo.com/?q=";
    private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:.*$");
    private static final Pattern HOST_PORT = Pattern.compile(
            "^(?:\\[[0-9A-Fa-f:.]+\\]|[A-Za-z0-9.-]+):[0-9]+(?:[/?#].*)?$");

    public enum Kind {
        NAVIGATION,
        SEARCH,
        INVALID
    }

    public static final class Result {
        private final Kind kind;
        private final String destination;

        private Result(Kind kind, String destination) {
            this.kind = kind;
            this.destination = destination;
        }

        public Kind getKind() {
            return kind;
        }

        public String getDestination() {
            return destination;
        }
    }

    public Result resolve(String rawInput) {
        if (rawInput == null) return invalid();
        String input = rawInput.trim();
        if (input.isEmpty()) return invalid();

        if (isHostPort(input)) return navigation("https://" + input);

        if (SCHEME.matcher(input).matches()) {
            return navigation(input);
        }

        if (isAddressLike(input)) return navigation("https://" + input);
        return search(input);
    }

    private boolean isAddressLike(String input) {
        if (containsWhitespace(input)) return false;
        return input.contains(".")
                || input.equalsIgnoreCase("localhost")
                || input.startsWith("[")
                || hasMultipleColons(input);
    }

    private boolean isHostPort(String input) {
        return HOST_PORT.matcher(input).matches();
    }

    private boolean hasMultipleColons(String input) {
        int first = input.indexOf(':');
        return first >= 0 && input.indexOf(':', first + 1) >= 0;
    }

    private boolean containsWhitespace(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isWhitespace(value.charAt(i))) return true;
        }
        return false;
    }

    /** Returns whether a raw destination passes the shared HTTP(S) navigation policy. */
    public boolean isAllowedHttpUrl(String rawUrl) {
        return normalizeHttpUrl(rawUrl) != null;
    }

    /** Returns true only when a valid HTTPS destination is supplied. */
    public boolean isHttpsUrl(String rawUrl) {
        String normalized = normalizeHttpUrl(rawUrl);
        return normalized != null
                && normalized.regionMatches(true, 0, "https://", 0, "https://".length());
    }

    private Result navigation(String candidate) {
        String normalized = normalizeHttpUrl(candidate);
        return normalized == null
                ? invalid()
                : new Result(Kind.NAVIGATION, normalized);
    }

    private String normalizeHttpUrl(String candidate) {
        if (candidate == null || candidate.isEmpty()) return null;
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c) || c == '\\') {
                return null;
            }
        }

        final URI uri;
        try {
            uri = new URI(candidate);
        } catch (Exception exception) {
            return null;
        }

        String scheme = uri.getScheme();
        if (scheme == null) return null;
        String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
        if (!normalizedScheme.equals("http") && !normalizedScheme.equals("https")) {
            return null;
        }

        String authority = uri.getRawAuthority();
        if (authority == null || authority.isEmpty() || uri.getRawUserInfo() != null
                || authority.indexOf('@') >= 0) {
            return null;
        }

        int authorityStart = candidate.indexOf("://");
        if (authorityStart < 0) return null;
        authorityStart += 3;
        int authorityEnd = candidate.length();
        for (char delimiter : new char[]{'/', '?', '#'}) {
            int index = candidate.indexOf(delimiter, authorityStart);
            if (index >= 0 && index < authorityEnd) authorityEnd = index;
        }
        if (authorityEnd <= authorityStart) return null;

        String rawAuthority = candidate.substring(authorityStart, authorityEnd);
        String host;
        String portSuffix = "";

        if (rawAuthority.startsWith("[")) {
            int closingBracket = rawAuthority.indexOf(']');
            if (closingBracket < 0) return null;
            host = rawAuthority.substring(0, closingBracket + 1);
            String remainder = rawAuthority.substring(closingBracket + 1);
            if (!remainder.isEmpty()) {
                if (!remainder.startsWith(":")) return null;
                if (!validPort(remainder.substring(1))) return null;
                portSuffix = remainder;
            }
            if (uri.getHost() == null) return null;
        } else {
            int colon = rawAuthority.lastIndexOf(':');
            String rawHost = rawAuthority;
            if (colon >= 0) {
                if (rawAuthority.indexOf(':') != colon) return null;
                rawHost = rawAuthority.substring(0, colon);
                String port = rawAuthority.substring(colon + 1);
                if (!validPort(port)) return null;
                portSuffix = ":" + port;
            }
            if (rawHost.isEmpty()) return null;
            try {
                host = IDN.toASCII(rawHost, IDN.USE_STD3_ASCII_RULES)
                        .toLowerCase(Locale.ROOT);
            } catch (IllegalArgumentException exception) {
                return null;
            }
            if (!validAsciiHost(host)) return null;
        }

        String normalizedAuthority = host + portSuffix;
        return candidate.substring(0, authorityStart)
                + normalizedAuthority + candidate.substring(authorityEnd);
    }

    private boolean validPort(String value) {
        if (value.isEmpty()) return false;
        try {
            int port = Integer.parseInt(value);
            return port >= 1 && port <= 65535;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private boolean validAsciiHost(String host) {
        if (host.isEmpty() || host.length() > 253 || host.startsWith(".")
                || host.contains("..")) return false;
        String withoutTrailingDot = host.endsWith(".")
                ? host.substring(0, host.length() - 1) : host;
        if (withoutTrailingDot.isEmpty()) return false;
        String[] labels = withoutTrailingDot.split("\\.", -1);
        for (String label : labels) {
            if (label.isEmpty() || label.length() > 63
                    || label.startsWith("-") || label.endsWith("-")) return false;
        }
        return true;
    }

    private Result search(String input) {
        try {
            return new Result(Kind.SEARCH, SEARCH_URL + URLEncoder.encode(input, "UTF-8"));
        } catch (java.io.UnsupportedEncodingException exception) {
            throw new AssertionError("UTF-8 must be supported", exception);
        }
    }

    private Result invalid() {
        return new Result(Kind.INVALID, null);
    }
}
