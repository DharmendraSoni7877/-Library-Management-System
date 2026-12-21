package com.library.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight zero-dependency JSON parser, serializer, and servlet HTTP response helper.
 * Eliminates external JSON library requirements for easy Eclipse/Tomcat deployment.
 */
public final class JsonUtil {

    private JsonUtil() {
    }

    // =========================================================================
    // Servlet Helpers
    // =========================================================================

    public static Map<String, Object> readJsonObject(HttpServletRequest req) throws IOException {
        req.setCharacterEncoding(StandardCharsets.UTF_8.name());
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        String raw = sb.toString().trim();
        if (raw.isEmpty()) {
            return new LinkedHashMap<>();
        }
        Object parsed = parse(raw);
        if (!(parsed instanceof Map<?, ?> map)) {
            throw new ValidationException("Request body must be a JSON object.");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) map;
        return result;
    }

    public static void sendJson(HttpServletResponse resp, int status, Object payload) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.setHeader("Cache-Control", "no-store");
        try (PrintWriter out = resp.getWriter()) {
            out.write(toJson(payload));
        }
    }

    public static void sendError(HttpServletResponse resp, int status, String message) throws IOException {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("error", message != null ? message : "Unexpected server error");
        error.put("status", status);
        sendJson(resp, status, error);
    }

    // =========================================================================
    // Typed Map Extractors
    // =========================================================================

    public static String getString(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val == null ? null : String.valueOf(val);
    }

    public static Integer getInteger(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) {
            return null;
        }
        if (val instanceof Number num) {
            return num.intValue();
        }
        String str = String.valueOf(val).trim();
        if (str.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(str);
        } catch (NumberFormatException ex) {
            throw new ValidationException("Field '" + key + "' must be a valid integer.");
        }
    }

    public static List<Integer> getIntList(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (!(val instanceof List<?> rawList)) {
            throw new ValidationException("Field '" + key + "' must be an array of IDs.");
        }
        List<Integer> ids = new ArrayList<>(rawList.size());
        for (Object item : rawList) {
            if (item instanceof Number num) {
                ids.add(num.intValue());
            } else if (item != null) {
                try {
                    ids.add(Integer.parseInt(String.valueOf(item).trim()));
                } catch (NumberFormatException ex) {
                    throw new ValidationException("Invalid ID in '" + key + "'.");
                }
            }
        }
        return ids;
    }

    // =========================================================================
    // JSON Serialization
    // =========================================================================

    public static String toJson(Object value) {
        StringBuilder sb = new StringBuilder(256);
        appendJson(sb, value);
        return sb.toString();
    }

    private static void appendJson(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof Boolean || value instanceof Number) {
            sb.append(value);
        } else if (value instanceof LocalDate || value instanceof LocalDateTime) {
            appendQuoted(sb, value.toString());
        } else if (value instanceof CharSequence cs) {
            appendQuoted(sb, cs.toString());
        } else if (value instanceof Map<?, ?> map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                appendQuoted(sb, String.valueOf(entry.getKey()));
                sb.append(':');
                appendJson(sb, entry.getValue());
            }
            sb.append('}');
        } else if (value instanceof Iterable<?> list) {
            sb.append('[');
            boolean first = true;
            for (Object item : list) {
                if (!first) sb.append(',');
                first = false;
                appendJson(sb, item);
            }
            sb.append(']');
        } else {
            appendQuoted(sb, value.toString());
        }
    }

    private static void appendQuoted(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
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
    }

    // =========================================================================
    // JSON Recursive-Descent Parser
    // =========================================================================

    public static Object parse(String json) {
        Parser parser = new Parser(json);
        Object value = parser.parseValue();
        parser.skipWhitespace();
        if (!parser.isAtEnd()) {
            throw new ValidationException("Unexpected trailing characters in JSON payload.");
        }
        return value;
    }

    private static final class Parser {
        private final String src;
        private int pos = 0;

        Parser(String src) {
            this.src = src;
        }

        boolean isAtEnd() {
            return pos >= src.length();
        }

        void skipWhitespace() {
            while (!isAtEnd() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        Object parseValue() {
            skipWhitespace();
            if (isAtEnd()) {
                throw new ValidationException("Unexpected end of JSON payload.");
            }
            char c = src.charAt(pos);
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> parseString();
                case 't', 'f' -> parseBoolean();
                case 'n' -> parseNull();
                default -> {
                    if (c == '-' || Character.isDigit(c)) {
                        yield parseNumber();
                    }
                    throw new ValidationException("Invalid JSON character at position " + pos + ".");
                }
            };
        }

        Map<String, Object> parseObject() {
            pos++; // '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (!isAtEnd() && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (isAtEnd() || src.charAt(pos) != '"') {
                    throw new ValidationException("Expected JSON object key at position " + pos + ".");
                }
                String key = parseString();
                skipWhitespace();
                if (isAtEnd() || src.charAt(pos) != ':') {
                    throw new ValidationException("Expected ':' after key '" + key + "'.");
                }
                pos++;
                Object val = parseValue();
                map.put(key, val);
                skipWhitespace();
                if (isAtEnd()) {
                    throw new ValidationException("Unterminated JSON object.");
                }
                char next = src.charAt(pos++);
                if (next == '}') {
                    return map;
                }
                if (next != ',') {
                    throw new ValidationException("Expected ',' or '}' in JSON object.");
                }
            }
        }

        List<Object> parseArray() {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (!isAtEnd() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWhitespace();
                if (isAtEnd()) {
                    throw new ValidationException("Unterminated JSON array.");
                }
                char next = src.charAt(pos++);
                if (next == ']') {
                    return list;
                }
                if (next != ',') {
                    throw new ValidationException("Expected ',' or ']' in JSON array.");
                }
            }
        }

        String parseString() {
            pos++; // opening '"'
            StringBuilder sb = new StringBuilder();
            while (!isAtEnd()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (isAtEnd()) {
                        throw new ValidationException("Unterminated escape sequence in JSON string.");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > src.length()) {
                                throw new ValidationException("Invalid unicode escape in JSON string.");
                            }
                            String hex = src.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                        }
                        default -> throw new ValidationException("Invalid escape '\\" + esc + "' in JSON.");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new ValidationException("Unterminated JSON string.");
        }

        Boolean parseBoolean() {
            if (src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new ValidationException("Invalid boolean literal at position " + pos + ".");
        }

        Object parseNull() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new ValidationException("Invalid null literal at position " + pos + ".");
        }

        Number parseNumber() {
            int start = pos;
            if (src.charAt(pos) == '-') pos++;
            while (!isAtEnd() && Character.isDigit(src.charAt(pos))) pos++;
            boolean isDecimal = false;
            if (!isAtEnd() && src.charAt(pos) == '.') {
                isDecimal = true;
                pos++;
                while (!isAtEnd() && Character.isDigit(src.charAt(pos))) pos++;
            }
            if (!isAtEnd() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                isDecimal = true;
                pos++;
                if (!isAtEnd() && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
                while (!isAtEnd() && Character.isDigit(src.charAt(pos))) pos++;
            }
            String numStr = src.substring(start, pos);
            try {
                if (isDecimal) {
                    return Double.parseDouble(numStr);
                }
                long l = Long.parseLong(numStr);
                if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                    return (int) l;
                }
                return l;
            } catch (NumberFormatException ex) {
                throw new ValidationException("Invalid number '" + numStr + "'.");
            }
        }
    }
}
