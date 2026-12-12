package com.sysdesign.graphql.parser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Recursive-descent parser for the core of the GraphQL query language: an optional
 * {@code query Name}, nested selection sets, and arguments with integer or string literals.
 * shortcut: no variables, fragments, aliases or directives; graphql-java handles the full spec.
 */
public final class QueryParser {

    public static final class SyntaxException extends RuntimeException {
        public SyntaxException(String message) {
            super(message);
        }
    }

    private final String src;
    private int pos;

    private QueryParser(String src) {
        this.src = src;
    }

    public static List<Field> parse(String query) {
        QueryParser p = new QueryParser(query);
        p.skip();
        if (p.src.startsWith("query", p.pos)) {
            p.pos += "query".length();
            p.skip();
            if (p.pos < p.src.length() && Character.isLetter(p.src.charAt(p.pos))) {
                p.name(); // operation name, e.g. "query UserPage { ... }"
            }
        }
        List<Field> fields = p.selectionSet();
        p.skip();
        if (p.pos != p.src.length()) {
            throw new SyntaxException("unexpected '" + p.src.charAt(p.pos) + "' at " + p.pos);
        }
        return fields;
    }

    private List<Field> selectionSet() {
        expect('{');
        List<Field> fields = new ArrayList<>();
        while (!peek('}')) {
            fields.add(field());
        }
        if (fields.isEmpty()) {
            throw new SyntaxException("empty selection set at " + pos);
        }
        return fields;
    }

    private Field field() {
        String name = name();
        Map<String, Object> args = new LinkedHashMap<>();
        if (peek('(')) {
            do {
                String arg = name();
                expect(':');
                args.put(arg, literal());
            } while (!peek(')'));
        }
        skip();
        List<Field> selections = pos < src.length() && src.charAt(pos) == '{' ? selectionSet() : List.of();
        return new Field(name, args, selections);
    }

    private Object literal() {
        skip();
        if (peek('"')) {
            int end = src.indexOf('"', pos);
            if (end < 0) {
                throw new SyntaxException("unterminated string");
            }
            String s = src.substring(pos, end);
            pos = end + 1;
            return s;
        }
        int start = pos;
        while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '-')) {
            pos++;
        }
        if (start == pos) {
            throw new SyntaxException("expected a value at " + pos);
        }
        return Long.parseLong(src.substring(start, pos));
    }

    private String name() {
        skip();
        int start = pos;
        while (pos < src.length() && (Character.isLetterOrDigit(src.charAt(pos)) || src.charAt(pos) == '_')) {
            pos++;
        }
        if (start == pos) {
            throw new SyntaxException("expected a name at " + pos);
        }
        return src.substring(start, pos);
    }

    private boolean peek(char c) {
        skip();
        if (pos < src.length() && src.charAt(pos) == c) {
            pos++;
            return true;
        }
        return false;
    }

    private void expect(char c) {
        if (!peek(c)) {
            throw new SyntaxException("expected '" + c + "' at " + pos);
        }
    }

    /** Whitespace and commas are insignificant in GraphQL. */
    private void skip() {
        while (pos < src.length() && (Character.isWhitespace(src.charAt(pos)) || src.charAt(pos) == ',')) {
            pos++;
        }
    }
}
