package com.extenza.browser.plugins;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Dependency-free tests for the host-rendered native panel contract. */
public final class PluginUiPanelContractSelfTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        acceptsBoundedPlainText();
        rejectsMissingAndUnexpectedFields();
        rejectsNonTextAndBlankValues();
        rejectsOversizedValues();
        rejectsControlCharacters();
        System.out.println("PluginUiPanelContract: " + assertions + " assertions passed");
    }

    private static void acceptsBoundedPlainText() throws Exception {
        Map<String, Object> payload = payload("Starter", "Line one\nLine two\tready");
        PluginUiPanelContract.PanelContent panel = PluginUiPanelContract.validate(payload);
        equal("Starter", panel.getTitle(), "title preserved");
        equal("Line one\nLine two\tready", panel.getMessage(), "message whitespace preserved");
        equal("<b>literal text</b>", PluginUiPanelContract.validate(
                payload("Plain text", "<b>literal text</b>")).getMessage(),
                "markup remains plain text for native TextView rendering");
    }

    private static void rejectsMissingAndUnexpectedFields() throws Exception {
        rejects(new LinkedHashMap<String, Object>(), "missing fields rejected");
        Map<String, Object> extra = payload("Title", "Message");
        extra.put("html", "<script>bad()</script>");
        rejects(extra, "unexpected fields rejected");
    }

    private static void rejectsNonTextAndBlankValues() throws Exception {
        Map<String, Object> nonText = payload("Title", 7);
        rejects(nonText, "non-text message rejected");
        rejects(payload(" ", "Message"), "blank title rejected");
        rejects(payload("Title", ""), "blank message rejected");
    }

    private static void rejectsOversizedValues() throws Exception {
        rejects(payload(repeat('t', PluginUiPanelContract.MAX_TITLE_LENGTH + 1), "Message"),
                "oversized title rejected");
        rejects(payload("Title", repeat('m', PluginUiPanelContract.MAX_MESSAGE_LENGTH + 1)),
                "oversized message rejected");
    }

    private static void rejectsControlCharacters() throws Exception {
        rejects(payload("Bad\nTitle", "Message"), "title newline rejected");
        rejects(payload("Title", "Bad" + ((char) 1) + "Message"), "message control character rejected");
    }

    private static Map<String, Object> payload(Object title, Object message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("message", message);
        return payload;
    }

    private static void rejects(Map<String, Object> payload, String message) throws Exception {
        assertions++;
        try {
            PluginUiPanelContract.validate(payload);
            throw new AssertionError(message);
        } catch (IOException expected) {
            // Expected: malformed UI contribution is rejected before rendering.
        }
    }

    private static String repeat(char value, int count) {
        StringBuilder result = new StringBuilder(count);
        for (int index = 0; index < count; index++) result.append(value);
        return result.toString();
    }

    private static void equal(Object expected, Object actual, String message) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected <" + expected
                    + "> but was <" + actual + ">");
        }
    }
}
