package com.designpatterns.behavioral.chainofresponsibility.before;

import java.util.Set;

/**
 * BEFORE: every check lives in one method.
 * <ul>
 *   <li>The order is hard-coded and checks cannot be reused or reconfigured.</li>
 *   <li>The method grows with every new rule (rate limiting, caching, ...).</li>
 * </ul>
 */
public class RequestProcessor {

    private final Set<String> validTokens;

    public RequestProcessor(Set<String> validTokens) {
        this.validTokens = validTokens;
    }

    public String process(Request request) {
        if (request.token() == null || !validTokens.contains(request.token())) {
            return "401 Unauthorized";
        }
        if (request.path().startsWith("/admin") && !"ADMIN".equals(request.role())) {
            return "403 Forbidden";
        }
        if (request.body() == null || request.body().isBlank()) {
            return "400 Bad Request";
        }
        return "200 OK";
    }
}
