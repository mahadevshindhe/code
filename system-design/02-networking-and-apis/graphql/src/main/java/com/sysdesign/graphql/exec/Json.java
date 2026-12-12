package com.sysdesign.graphql.exec;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Just enough JSON output for responses (shortcut: no escaping of control characters; use Jackson in real code). */
public final class Json {

    private Json() {
    }

    public static String write(Object value) {
        return switch (value) {
            case null -> "null";
            case String s -> '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
            case Map<?, ?> m -> m.entrySet().stream()
                    .map(e -> write(String.valueOf(e.getKey())) + ":" + write(e.getValue()))
                    .collect(Collectors.joining(",", "{", "}"));
            case List<?> l -> l.stream().map(Json::write).collect(Collectors.joining(",", "[", "]"));
            default -> String.valueOf(value);
        };
    }
}
