package com.extenza.browser.plugins;

/** Dependency-free tests for the process-local navigation snapshot boundary. */
public final class PluginNavigationStateSelfTest {
    private static int assertions;

    public static void main(String[] args) {
        PluginNavigationState.update("https://Example.com:8443/path?q=secret#fragment");
        equal("https://Example.com:8443/path?q=secret#fragment",
                PluginNavigationState.currentUrl(), "valid HTTPS URL retained");
        PluginNavigationState.update("http://example.org/path");
        equal("http://example.org/path", PluginNavigationState.currentUrl(), "HTTP URL retained");
        PluginNavigationState.update("file:///data/private.txt");
        equal("", PluginNavigationState.currentUrl(), "file URL blocked");
        PluginNavigationState.update("javascript:alert(1)");
        equal("", PluginNavigationState.currentUrl(), "script URL blocked");
        PluginNavigationState.update("https://");
        equal("", PluginNavigationState.currentUrl(), "hostless URL blocked");
        System.out.println("PluginNavigationState: " + assertions + " assertions passed");
    }

    private static void equal(Object expected, Object actual, String label) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
