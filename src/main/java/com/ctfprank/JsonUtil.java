package com.ctfprank;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight, zero-dependency RFC 8259 JSON parser (for flat JSON objects) and
 * serializer with full UTF-8 / emoji / Tamil Unicode support.
 */
public final class JsonUtil {

    private JsonUtil() {
    }

    public static Map<String, Object> parseObject(String json) {
        if (json == null) {
            throw new IllegalArgumentException("JSON payload is empty.");
        }
        Parser parser = new Parser(json);
        Map<String, Object> result = parser.readObject();
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw new IllegalArgumentException("Unexpected trailing characters in JSON.");
        }
        return result;
    }

    public static String quote(String value) {
        if (value == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    public static String errorJson(String message) {
        return "{\"error\":" + quote(message) + "}";
    }

    public static String rawArray(List<String> jsonObjects) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < jsonObjects.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(jsonObjects.get(i));
        }
        sb.append(']');
        return sb.toString();
    }

    private static final class Parser {
        private final String input;
        private int pos;

        Parser(String input) {
            this.input = input;
            this.pos = 0;
        }

        boolean isAtEnd() {
            return pos >= input.length();
        }

        void skipWhitespace() {
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        Map<String, Object> readObject() {
            skipWhitespace();
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (peek() == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (peek() != '"') {
                    throw new IllegalArgumentException("Expected string key in JSON object.");
                }
                String key = readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                Object value = readValue();
                map.put(key, value);
                skipWhitespace();
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == '}') {
                    pos++;
                    return map;
                } else {
                    throw new IllegalArgumentException("Expected ',' or '}' in JSON object.");
                }
            }
        }

        Object readValue() {
            skipWhitespace();
            if (isAtEnd()) {
                throw new IllegalArgumentException("Unexpected end of JSON input.");
            }
            char c = input.charAt(pos);
            if (c == '"') {
                return readString();
            }
            if (c == 't') {
                expectLiteral("true");
                return Boolean.TRUE;
            }
            if (c == 'f') {
                expectLiteral("false");
                return Boolean.FALSE;
            }
            if (c == 'n') {
                expectLiteral("null");
                return null;
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                return readNumber();
            }
            throw new IllegalArgumentException("Unsupported JSON value starting with '" + c + "'.");
        }

        String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (!isAtEnd()) {
                char c = input.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (isAtEnd()) {
                        throw new IllegalArgumentException("Unterminated escape sequence in JSON string.");
                    }
                    char esc = input.charAt(pos++);
                    switch (esc) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > input.length()) {
                                throw new IllegalArgumentException("Invalid Unicode escape in JSON string.");
                            }
                            String hex = input.substring(pos, pos + 4);
                            pos += 4;
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException e) {
                                throw new IllegalArgumentException("Invalid hex digits in Unicode escape.");
                            }
                        }
                        default -> throw new IllegalArgumentException("Invalid escape character '\\" + esc + "'.");
                    }
                } else if (c < 0x20) {
                    throw new IllegalArgumentException("Unescaped control character in JSON string.");
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string.");
        }

        Number readNumber() {
            int start = pos;
            if (peek() == '-') {
                pos++;
            }
            boolean hasDigits = false;
            while (!isAtEnd() && Character.isDigit(input.charAt(pos))) {
                hasDigits = true;
                pos++;
            }
            if (!hasDigits) {
                throw new IllegalArgumentException("Invalid number in JSON.");
            }
            boolean isFloat = false;
            if (!isAtEnd() && input.charAt(pos) == '.') {
                isFloat = true;
                pos++;
                boolean fracDigits = false;
                while (!isAtEnd() && Character.isDigit(input.charAt(pos))) {
                    fracDigits = true;
                    pos++;
                }
                if (!fracDigits) {
                    throw new IllegalArgumentException("Invalid fractional number in JSON.");
                }
            }
            if (!isAtEnd() && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
                isFloat = true;
                pos++;
                if (!isAtEnd() && (input.charAt(pos) == '+' || input.charAt(pos) == '-')) {
                    pos++;
                }
                boolean expDigits = false;
                while (!isAtEnd() && Character.isDigit(input.charAt(pos))) {
                    expDigits = true;
                    pos++;
                }
                if (!expDigits) {
                    throw new IllegalArgumentException("Invalid exponent in JSON number.");
                }
            }
            String token = input.substring(start, pos);
            try {
                if (isFloat) {
                    return Double.parseDouble(token);
                }
                return Long.parseLong(token);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Number out of range in JSON.");
            }
        }

        void expectLiteral(String literal) {
            if (!input.startsWith(literal, pos)) {
                throw new IllegalArgumentException("Expected literal '" + literal + "' in JSON.");
            }
            pos += literal.length();
        }

        void expect(char expected) {
            if (isAtEnd() || input.charAt(pos) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "' in JSON.");
            }
            pos++;
        }

        char peek() {
            if (isAtEnd()) {
                throw new IllegalArgumentException("Unexpected end of JSON input.");
            }
            return input.charAt(pos);
        }
    }
}
