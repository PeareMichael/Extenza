package com.extenza.browser.plugins.v2;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Strict Semantic Versioning 2.0 parser and precedence comparator.
 * Build metadata is retained only as input syntax and does not affect precedence.
 */
public final class PluginVersion implements Comparable<PluginVersion> {
    private static final Pattern VERSION = Pattern.compile(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)"
            + "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?"
            + "(?:\\+([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?$");

    private final BigInteger major;
    private final BigInteger minor;
    private final BigInteger patch;
    private final List<String> prerelease;

    private PluginVersion(BigInteger major, BigInteger minor, BigInteger patch,
            List<String> prerelease) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.prerelease = Collections.unmodifiableList(new ArrayList<>(prerelease));
    }

    public static PluginVersion parse(String value) {
        if (value == null || value.length() > 128) {
            throw new IllegalArgumentException("Version is missing or too long.");
        }
        java.util.regex.Matcher matcher = VERSION.matcher(value);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Version is not valid Semantic Versioning 2.0.");
        }
        List<String> identifiers = new ArrayList<>();
        String prerelease = matcher.group(4);
        if (prerelease != null) {
            String[] parts = prerelease.split("\\.", -1);
            for (String part : parts) {
                if (part.isEmpty()) throw new IllegalArgumentException("Empty prerelease identifier.");
                if (isNumeric(part) && part.length() > 1 && part.charAt(0) == '0') {
                    throw new IllegalArgumentException("Numeric prerelease identifiers cannot have leading zeroes.");
                }
                identifiers.add(part);
            }
        }
        return new PluginVersion(new BigInteger(matcher.group(1)),
                new BigInteger(matcher.group(2)), new BigInteger(matcher.group(3)), identifiers);
    }

    public static boolean isValid(String value) {
        try {
            parse(value);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @Override
    public int compareTo(PluginVersion other) {
        if (other == null) throw new NullPointerException("other");
        int result = major.compareTo(other.major);
        if (result != 0) return result;
        result = minor.compareTo(other.minor);
        if (result != 0) return result;
        result = patch.compareTo(other.patch);
        if (result != 0) return result;

        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0;
        if (prerelease.isEmpty()) return 1;
        if (other.prerelease.isEmpty()) return -1;

        int count = Math.min(prerelease.size(), other.prerelease.size());
        for (int i = 0; i < count; i++) {
            String left = prerelease.get(i);
            String right = other.prerelease.get(i);
            boolean leftNumeric = isNumeric(left);
            boolean rightNumeric = isNumeric(right);
            if (leftNumeric && rightNumeric) {
                result = compareNumericIdentifiers(left, right);
            } else if (leftNumeric != rightNumeric) {
                result = leftNumeric ? -1 : 1;
            } else {
                result = left.compareTo(right);
            }
            if (result != 0) return result;
        }
        return Integer.compare(prerelease.size(), other.prerelease.size());
    }

    private static int compareNumericIdentifiers(String left, String right) {
        if (left.length() != right.length()) return Integer.compare(left.length(), right.length());
        return left.compareTo(right);
    }

    private static boolean isNumeric(String value) {
        if (value.isEmpty()) return false;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < '0' || value.charAt(i) > '9') return false;
        }
        return true;
    }
}
