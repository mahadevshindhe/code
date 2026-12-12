package com.sysdesign.rest.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An RFC 9457 problem detail, thrown by handlers and rendered as application/problem+json. */
public final class Problem extends RuntimeException {

    private final int status;
    private final String type;
    private final String title;
    private final List<Map<String, Object>> errors;

    public Problem(int status, String type, String title, String detail, List<Map<String, Object>> errors) {
        super(detail);
        this.status = status;
        this.type = type;
        this.title = title;
        this.errors = errors;
    }

    public Problem(int status, String type, String title, String detail) {
        this(status, type, title, detail, List.of());
    }

    public int status() {
        return status;
    }

    public Map<String, Object> toJson(String instance) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("type", "https://api.shop.example/problems/" + type);
        json.put("title", title);
        json.put("status", status);
        json.put("detail", getMessage());
        json.put("instance", instance);
        if (!errors.isEmpty()) {
            json.put("errors", errors);
        }
        return json;
    }

    public static Map<String, Object> fieldError(String field, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("field", field);
        error.put("message", message);
        return error;
    }
}
