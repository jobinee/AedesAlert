package ph.aedesalert.core;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.*;

/** Tiny JSON writer and parser so the project needs no external libraries. */
public final class Json {
    private Json() {}

    // ------------------------------------------------------------------ writing

    public static String stringify(Object value) {
        StringBuilder sb = new StringBuilder();
        write(sb, value);
        return sb.toString();
    }

    private static void write(StringBuilder sb, Object o) {
        try {
            if (o == null) sb.append("null");
            else if (o instanceof Boolean || o instanceof Integer || o instanceof Long) sb.append(o);
            else if (o instanceof Number n) writeNumber(sb, n.doubleValue());
            else if (o instanceof Enum<?> e) quote(sb, e.name());
            else if (o instanceof CharSequence || o instanceof Character) quote(sb, o.toString());
            else if (o instanceof Map<?, ?> m) writeMap(sb, m);
            else if (o instanceof Iterable<?> it) {
                sb.append('[');
                boolean first = true;
                for (Object x : it) { if (!first) sb.append(','); first = false; write(sb, x); }
                sb.append(']');
            } else if (o.getClass().isArray()) {
                sb.append('[');
                for (int i = 0; i < Array.getLength(o); i++) { if (i > 0) sb.append(','); write(sb, Array.get(o, i)); }
                sb.append(']');
            } else if (o.getClass().isRecord()) {
                Map<String, Object> m = new LinkedHashMap<>();
                for (RecordComponent rc : o.getClass().getRecordComponents()) {
                    Method acc = rc.getAccessor();
                    acc.setAccessible(true);
                    m.put(rc.getName(), acc.invoke(o));
                }
                writeMap(sb, m);
            } else writeMap(sb, beanProperties(o));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot serialise " + o.getClass(), e);
        }
    }

    private static void writeNumber(StringBuilder sb, double d) {
        if (!Double.isFinite(d)) sb.append("null");
        else if (d == Math.rint(d) && Math.abs(d) < 1e15) sb.append((long) d);
        else sb.append(d);
    }

    private static void writeMap(StringBuilder sb, Map<?, ?> m) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> e : m.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            quote(sb, String.valueOf(e.getKey()));
            sb.append(':');
            write(sb, e.getValue());
        }
        sb.append('}');
    }

    /** Reads JavaBean style getters (getX / isX) into a sorted map. */
    private static Map<String, Object> beanProperties(Object o) throws ReflectiveOperationException {
        Map<String, Object> props = new TreeMap<>();
        for (Method m : o.getClass().getMethods()) {
            if (m.getParameterCount() != 0 || Modifier.isStatic(m.getModifiers()) || m.getReturnType() == void.class) continue;
            String name = m.getName(), prop;
            if (name.startsWith("get") && name.length() > 3 && !name.equals("getClass")) prop = name.substring(3);
            else if (name.startsWith("is") && name.length() > 2 && m.getReturnType() == boolean.class) prop = name.substring(2);
            else continue;
            m.setAccessible(true);
            props.put(Character.toLowerCase(prop.charAt(0)) + prop.substring(1), m.invoke(o));
        }
        return props;
    }

    private static void quote(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> { if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c); }
            }
        }
        sb.append('"');
    }

    // ------------------------------------------------------------------ reading

    /** Parses JSON into Map, List, String, Double, Boolean or null. */
    public static Object parse(String text) {
        Parser p = new Parser(text);
        Object v = p.value();
        p.ws();
        if (p.i != text.length()) throw p.error("Unexpected data after the JSON value");
        return v;
    }

    private static final class Parser {
        private final String s;
        private int i, depth;

        Parser(String s) { this.s = s; }

        IllegalArgumentException error(String msg) { return new IllegalArgumentException(msg + " at position " + i); }

        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        Object value() {
            ws();
            if (i >= s.length()) throw error("Unexpected end of JSON");
            return switch (s.charAt(i)) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Object literal(String word, Object result) {
            if (!s.startsWith(word, i)) throw error("Unexpected token");
            i += word.length();
            return result;
        }

        private Map<String, Object> object() {
            if (++depth > 64) throw error("JSON is nested too deeply");
            Map<String, Object> m = new LinkedHashMap<>();
            i++;
            ws();
            if (i < s.length() && s.charAt(i) == '}') { i++; depth--; return m; }
            while (true) {
                ws();
                String key = string();
                ws();
                expect(':');
                m.put(key, value());
                ws();
                if (i >= s.length()) throw error("Unterminated object");
                char c = s.charAt(i++);
                if (c == '}') break;
                if (c != ',') throw error("Expected ',' or '}'");
            }
            depth--;
            return m;
        }

        private List<Object> array() {
            if (++depth > 64) throw error("JSON is nested too deeply");
            List<Object> list = new ArrayList<>();
            i++;
            ws();
            if (i < s.length() && s.charAt(i) == ']') { i++; depth--; return list; }
            while (true) {
                list.add(value());
                ws();
                if (i >= s.length()) throw error("Unterminated array");
                char c = s.charAt(i++);
                if (c == ']') break;
                if (c != ',') throw error("Expected ',' or ']'");
            }
            depth--;
            return list;
        }

        private void expect(char c) {
            if (i >= s.length() || s.charAt(i) != c) throw error("Expected '" + c + "'");
            i++;
        }

        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                if (i >= s.length()) break;
                char e = s.charAt(i++);
                switch (e) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> {
                        if (i + 4 > s.length()) throw error("Bad unicode escape");
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                    }
                    default -> sb.append(e);
                }
            }
            throw error("Unterminated string");
        }

        private Double number() {
            int start = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (start == i) throw error("Unexpected character '" + s.charAt(i) + "'");
            return Double.parseDouble(s.substring(start, i));
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Builds an ordered map from alternating key/value arguments (values may be null). */
    public static Map<String, Object> obj(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(String.valueOf(kv[i]), kv[i + 1]);
        return m;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asMap(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<>(); }

    @SuppressWarnings("unchecked")
    public static List<Object> asList(Object o) { return o instanceof List ? (List<Object>) o : new ArrayList<>(); }

    public static String str(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v == null ? "" : v.toString().trim();
    }

    public static double num(Map<String, Object> m, String key, double fallback) {
        Object v = m.get(key);
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s && !s.isBlank()) {
            try { return Double.parseDouble(s.trim()); } catch (NumberFormatException ignored) { /* use fallback */ }
        }
        return fallback;
    }

    public static long lng(Map<String, Object> m, String key) { return (long) num(m, key, 0); }

    public static boolean bool(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof Boolean b ? b : v != null && "true".equalsIgnoreCase(v.toString());
    }
}
