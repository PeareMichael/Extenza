package com.extenza.browser;

/**
 * Dependency-free executable tests for AddressInputResolver.
 * Run with scripts/test-address-resolver.sh.
 */
public final class AddressInputResolverSelfTest {
    private static final AddressInputResolver RESOLVER = new AddressInputResolver();
    private static int assertions;

    public static void main(String[] args) {
        acceptsExplicitHttpAndHttpsUrls();
        addsHttpsToDomainLocalhostAndHostPortInputs();
        supportsInternationalDomainNamesAndBracketedIpv6();
        turnsOrdinaryTextIntoAnEncodedSearch();
        rejectsUnsupportedSchemesAndCredentials();
        rejectsMalformedHostsAndPorts();
        rejectsNullAndEmptyInput();
        sharesOneHttpNavigationPolicyAcrossTheBrowser();
        System.out.println("AddressInputResolver: " + assertions + " assertions passed");
    }

    private static void sharesOneHttpNavigationPolicyAcrossTheBrowser() {
        assertTrue(RESOLVER.isAllowedHttpUrl("http://example.com"), "valid HTTP allowed");
        assertTrue(RESOLVER.isAllowedHttpUrl("https://example.com"), "valid HTTPS allowed");
        assertFalse(RESOLVER.isAllowedHttpUrl("javascript:alert(1)"),
                "script scheme blocked");
        assertFalse(RESOLVER.isAllowedHttpUrl("https://user@example.com"),
                "credentials blocked");
        assertTrue(RESOLVER.isHttpsUrl("HTTPS://example.com"), "HTTPS recognised");
        assertFalse(RESOLVER.isHttpsUrl("http://example.com"), "HTTP not secure");
    }

    private static void acceptsExplicitHttpAndHttpsUrls() {
        assertNavigation("http://example.com", "http://example.com");
        assertNavigation("https://example.com/path?q=one#top",
                "https://example.com/path?q=one#top");
    }

    private static void addsHttpsToDomainLocalhostAndHostPortInputs() {
        assertNavigation("example.com", "https://example.com");
        assertNavigation("localhost", "https://localhost");
        assertNavigation("localhost:8080/path", "https://localhost:8080/path");
        assertNavigation("127.0.0.1:8080", "https://127.0.0.1:8080");
    }

    private static void supportsInternationalDomainNamesAndBracketedIpv6() {
        assertNavigation("münich.example", "https://xn--mnich-kva.example");
        assertNavigation("[2001:db8::1]", "https://[2001:db8::1]");
    }

    private static void turnsOrdinaryTextIntoAnEncodedSearch() {
        AddressInputResolver.Result result = RESOLVER.resolve("  hello world  ");
        assertEquals(AddressInputResolver.Kind.SEARCH, result.getKind(), "search kind");
        assertEquals("https://duckduckgo.com/?q=hello+world",
                result.getDestination(), "encoded search destination");
    }

    private static void rejectsUnsupportedSchemesAndCredentials() {
        assertInvalid("javascript:alert(1)");
        assertInvalid("ftp://example.com");
        assertInvalid("https://user@example.com");
    }

    private static void rejectsMalformedHostsAndPorts() {
        assertInvalid("https://bad host");
        assertInvalid("https://example.com:0");
        assertInvalid("https://example.com:65536");
        assertInvalid("https://example.com:");
        assertInvalid("2001:db8::1");
    }

    private static void rejectsNullAndEmptyInput() {
        assertInvalid(null);
        assertInvalid("   ");
    }

    private static void assertNavigation(String input, String expected) {
        AddressInputResolver.Result result = RESOLVER.resolve(input);
        assertEquals(AddressInputResolver.Kind.NAVIGATION, result.getKind(),
                "navigation kind for " + input);
        assertEquals(expected, result.getDestination(),
                "navigation destination for " + input);
    }

    private static void assertInvalid(String input) {
        AddressInputResolver.Result result = RESOLVER.resolve(input);
        assertEquals(AddressInputResolver.Kind.INVALID, result.getKind(),
                "invalid kind for " + input);
        assertEquals(null, result.getDestination(), "invalid destination for " + input);
    }

    private static void assertTrue(boolean value, String message) {
        assertEquals(Boolean.TRUE, value, message);
    }

    private static void assertFalse(boolean value, String message) {
        assertEquals(Boolean.FALSE, value, message);
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected <" + expected
                    + "> but was <" + actual + ">");
        }
    }
}
