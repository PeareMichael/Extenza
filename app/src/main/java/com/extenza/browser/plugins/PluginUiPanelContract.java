package com.extenza.browser.plugins;

import java.io.IOException;
import java.util.Map;

/** Strict version-1 schema and text bounds for host-rendered plugin information panels. */
public final class PluginUiPanelContract {
    public static final int MAX_TITLE_LENGTH = 60;
    public static final int MAX_MESSAGE_LENGTH = 1200;

    private PluginUiPanelContract() { }

    public static PanelContent validate(Map<String, Object> payload) throws IOException {
        if (payload == null || payload.size() != 2
                || !payload.containsKey("title") || !payload.containsKey("message")) {
            throw new IOException("Unexpected panel payload");
        }
        return new PanelContent(
                requireText(payload.get("title"), MAX_TITLE_LENGTH, false),
                requireText(payload.get("message"), MAX_MESSAGE_LENGTH, true));
    }

    private static String requireText(Object value, int maximum, boolean allowLineBreaks)
            throws IOException {
        if (!(value instanceof String)) throw new IOException("Panel content must be text");
        String text = ((String) value).trim();
        if (text.isEmpty() || text.length() > maximum) {
            throw new IOException("Panel content length is invalid");
        }
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            boolean permittedWhitespace = allowLineBreaks
                    && (character == '\n' || character == '\t');
            if (Character.isISOControl(character) && !permittedWhitespace) {
                throw new IOException("Panel content contains control characters");
            }
        }
        return text;
    }

    public static final class PanelContent {
        private final String title;
        private final String message;

        private PanelContent(String title, String message) {
            this.title = title;
            this.message = message;
        }

        public String getTitle() { return title; }
        public String getMessage() { return message; }
    }
}
