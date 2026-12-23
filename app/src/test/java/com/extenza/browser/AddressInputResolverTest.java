package com.extenza.browser;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class AddressInputResolverTest {
    private final AddressInputResolver resolver = new AddressInputResolver();

    @Test
    public void acceptsExplicitHttpAndHttpsUrls() {
        assertNavigation("http://example.com", "http://example.com");
        assertNavigation("https://example.com/path?q=one#top",
                "https://example.com/path?q=one#top");
    }

    @Test
    public void addsHttpsToDomainLocalhostAndHostPortInputs() {
        assertNavigation("example.com", "https://example.com");
        assertNavigation("localhost", "https://localhost");
        assertNavigation("localhost:8080/path", "https://localhost:8080/path");
        assertNavigation("127.0.0.1:8080", "https://127.0.0.1:8080");
    }

    @Test
    public void supportsInternationalDomainNamesAndBracketedIpv6() {
        assertNavigation("münich.example", "https://xn--mnich-kva.example");
        assertNavigation("[2001:db8::1]", "https://[2001:db8::1]");
    }

    @Test
    public void turnsOrdinaryTextIntoAnEncodedSearch() {
        AddressInputResolver.Result result = resolver.resolve("  hello world  ");
        assertEquals(AddressInputResolver.Kind.SEARCH, result.getKind());
        assertEquals("https://duckduckgo.com/?q=hello+world", result.getDestination());
    }

    @Test
    public void rejectsUnsupportedSchemesAndCredentials() {
        assertInvalid("javascript:alert(1)");
        assertInvalid("ftp://example.com");
        assertInvalid("https://user@example.com");
    }

    @Test
    public void rejectsMalformedHostsAndPorts() {
        assertInvalid("https://bad host");
        assertInvalid("https://example.com:0");
        assertInvalid("https://example.com:65536");
        assertInvalid("https://example.com:");
        assertInvalid("2001:db8::1");
    }

    @Test
    public void rejectsNullAndEmptyInput() {
        assertInvalid(null);
        assertInvalid("   ");
    }

    private void assertNavigation(String input, String expected) {
        AddressInputResolver.Result result = resolver.resolve(input);
        assertEquals(AddressInputResolver.Kind.NAVIGATION, result.getKind());
        assertEquals(expected, result.getDestination());
    }

    private void assertInvalid(String input) {
        AddressInputResolver.Result result = resolver.resolve(input);
        assertEquals(AddressInputResolver.Kind.INVALID, result.getKind());
        assertNull(result.getDestination());
    }
}
