package com.extenza.browser.plugins;

import java.io.IOException;

/** Dependency-free regression tests for GitHub release redirect destinations. */
public final class GitHubHttpsRedirectPolicySelfTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        allow("https://github.com/owner/repo/releases/download/v1/plugin.zip");
        allow("https://api.github.com/repos/owner/repo/releases/latest");
        allow("https://release-assets.githubusercontent.com/path/file.zip");
        allow("https://objects.githubusercontent.com/path/file.zip");
        allow("https://private-user-content.github.com/path/file.zip");
        allow("https://githubusercontent.com/path/file.zip");

        deny("http://github.com/owner/repo/file.zip");
        deny("https://evil.example/file.zip");
        deny("https://github.com.evil.example/file.zip");
        deny("https://evilgithub.com/file.zip");
        deny("https://user@github.com/file.zip");
        deny("https://github.com:444/file.zip");
        deny("https://github.com/file.zip#fragment");
        deny("javascript:alert(1)");
        deny("https:///missing-host");

        equal("https://release-assets.githubusercontent.com/plugin.zip",
                GitHubHttpsRedirectPolicy.resolveTrusted(
                        "https://github.com/owner/repo/releases/latest",
                        "https://release-assets.githubusercontent.com/plugin.zip"));
        equal("https://github.com/owner/repo/next",
                GitHubHttpsRedirectPolicy.resolveTrusted(
                        "https://github.com/owner/repo/current", "next"));
        denyRedirect("https://github.com/owner/repo/current", "http://evil.example/file");
        denyRedirect("https://github.com/owner/repo/current", "//evil.example/file");
        denyRedirect("https://github.com/owner/repo/current", "https://github.com.evil.example/file");
        System.out.println("GitHub HTTPS redirect policy: " + assertions + " assertions passed");
    }

    private static void allow(String value) throws Exception {
        GitHubHttpsRedirectPolicy.requireTrusted(value);
        assertions++;
    }

    private static void deny(String value) throws Exception {
        try {
            GitHubHttpsRedirectPolicy.requireTrusted(value);
            throw new AssertionError("Expected URL to be rejected: " + value);
        } catch (IOException expected) { assertions++; }
    }

    private static void denyRedirect(String base, String location) throws Exception {
        try {
            GitHubHttpsRedirectPolicy.resolveTrusted(base, location);
            throw new AssertionError("Expected redirect to be rejected: " + location);
        } catch (IOException expected) { assertions++; }
    }

    private static void equal(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
        assertions++;
    }
}
