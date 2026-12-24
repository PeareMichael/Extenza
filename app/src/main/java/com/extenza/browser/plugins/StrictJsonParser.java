package com.extenza.browser.plugins;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small strict JSON parser for untrusted plugin manifests. */
public final class StrictJsonParser {
    private static final int MAX_INPUT_CHARS = 64 * 1024;
    private static final int MAX_DEPTH = 16;
    private static final int MAX_NODES = 8192;
    private static final int MAX_STRING_CHARS = 8192;

    private final String source;
    private int position;
    private int nodes;

    private StrictJsonParser(String source) {
        this.source = source;
    }

    public static Object parse(String source) throws ParseException {
        if (source == null || source.length() > MAX_INPUT_CHARS) {
            throw new ParseException("Manifest JSON is missing or too large");
        }
        StrictJsonParser parser = new StrictJsonParser(source);
        Object value = parser.parseValue(0);
        parser.skipWhitespace();
        if (parser.position != source.length()) parser.fail("Trailing content");
        return value;
    }

    private Object parseValue(int depth) throws ParseException {
        if (depth > MAX_DEPTH) fail("Maximum nesting exceeded");
        if (++nodes > MAX_NODES) fail("Maximum value count exceeded");
        skipWhitespace();
        if (position >= source.length()) fail("Unexpected end of input");
        char current = source.charAt(position);
        if (current == '{') return parseObject(depth + 1);
        if (current == '[') return parseArray(depth + 1);
        if (current == '"') return parseString();
        if (current == 't') return parseLiteral("true", Boolean.TRUE);
        if (current == 'f') return parseLiteral("false", Boolean.FALSE);
        if (current == 'n') return parseLiteral("null", null);
        if (current == '-' || (current >= '0' && current <= '9')) return parseNumber();
        fail("Unexpected token");
        return null;
    }

    private Map<String, Object> parseObject(int depth) throws ParseException {
        expect('{');
        skipWhitespace();
        Map<String, Object> object = new LinkedHashMap<>();
        if (consume('}')) return object;
        while (true) {
            skipWhitespace();
            if (position >= source.length() || source.charAt(position) != '"') {
                fail("Object key must be a string");
            }
            String key = parseString();
            if (object.containsKey(key)) fail("Duplicate object key");
            skipWhitespace();
            expect(':');
            Object value = parseValue(depth);
            object.put(key, value);
            skipWhitespace();
            if (consume('}')) return object;
            expect(',');
        }
    }

    private List<Object> parseArray(int depth) throws ParseException {
        expect('[');
        skipWhitespace();
        List<Object> array = new ArrayList<>();
        if (consume(']')) return array;
        while (true) {
            array.add(parseValue(depth));
            skipWhitespace();
            if (consume(']')) return array;
            expect(',');
        }
    }

    private String parseString() throws ParseException {
        expect('"');
        StringBuilder result = new StringBuilder();
        while (position < source.length()) {
            char current = source.charAt(position++);
            if (current == '"') {
                if (result.length() > MAX_STRING_CHARS || !hasValidSurrogates(result)) {
                    fail("Invalid or oversized string");
                }
                return result.toString();
            }
            if (current < 0x20) fail("Unescaped control character");
            if (current != '\\') {
                result.append(current);
                continue;
            }
            if (position >= source.length()) fail("Incomplete escape");
            char escape = source.charAt(position++);
            switch (escape) {
                case '"': result.append('"'); break;
                case '\\': result.append('\\'); break;
                case '/': result.append('/'); break;
                case 'b': result.append('\b'); break;
                case 'f': result.append('\f'); break;
                case 'n': result.append('\n'); break;
                case 'r': result.append('\r'); break;
                case 't': result.append('\t'); break;
                case 'u':
                    if (position + 4 > source.length()) fail("Incomplete unicode escape");
                    int code = 0;
                    for (int i = 0; i < 4; i++) {
                        int digit = Character.digit(source.charAt(position++), 16);
                        if (digit < 0) fail("Invalid unicode escape");
                        code = (code << 4) | digit;
                    }
                    result.append((char) code);
                    break;
                default: fail("Invalid string escape");
            }
            if (result.length() > MAX_STRING_CHARS) fail("String too large");
        }
        fail("Unterminated string");
        return null;
    }

    private boolean hasValidSurrogates(CharSequence value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(i + 1))) {
                    return false;
                }
                i++;
            } else if (Character.isLowSurrogate(c)) {
                return false;
            }
        }
        return true;
    }

    private Object parseNumber() throws ParseException {
        int start = position;
        consume('-');
        if (consume('0')) {
            if (position < source.length() && isDigit(source.charAt(position))) {
                fail("Leading zero in number");
            }
        } else {
            if (position >= source.length() || source.charAt(position) < '1'
                    || source.charAt(position) > '9') fail("Invalid number");
            while (position < source.length() && isDigit(source.charAt(position))) position++;
        }
        boolean decimal = false;
        if (consume('.')) {
            decimal = true;
            int digits = position;
            while (position < source.length() && isDigit(source.charAt(position))) position++;
            if (digits == position) fail("Missing fraction digits");
        }
        if (position < source.length()
                && (source.charAt(position) == 'e' || source.charAt(position) == 'E')) {
            decimal = true;
            position++;
            if (position < source.length()
                    && (source.charAt(position) == '+' || source.charAt(position) == '-')) {
                position++;
            }
            int digits = position;
            while (position < source.length() && isDigit(source.charAt(position))) position++;
            if (digits == position) fail("Missing exponent digits");
        }
        String token = source.substring(start, position);
        try {
            return decimal ? new BigDecimal(token) : Long.valueOf(token);
        } catch (NumberFormatException exception) {
            fail("Number out of range");
            return null;
        }
    }

    private Object parseLiteral(String token, Object value) throws ParseException {
        if (!source.startsWith(token, position)) fail("Invalid literal");
        position += token.length();
        return value;
    }

    private void skipWhitespace() {
        while (position < source.length()) {
            char c = source.charAt(position);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') position++;
            else return;
        }
    }

    private boolean consume(char expected) {
        if (position < source.length() && source.charAt(position) == expected) {
            position++;
            return true;
        }
        return false;
    }

    private void expect(char expected) throws ParseException {
        if (!consume(expected)) fail("Expected token");
    }

    private boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private void fail(String message) throws ParseException {
        throw new ParseException(message + " at offset " + position);
    }

    public static final class ParseException extends Exception {
        ParseException(String message) {
            super(message);
        }
    }
}
