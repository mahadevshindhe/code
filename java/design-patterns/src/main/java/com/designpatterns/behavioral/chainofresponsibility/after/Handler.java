package com.designpatterns.behavioral.chainofresponsibility.after;

import java.util.Set;

/**
 * AFTER: each check is its own handler. A handler either stops the request
 * with an error or passes it to the next one. Chains are assembled at runtime
 * in any order, and each handler is tested alone.
 */
public abstract class Handler {

    private Handler next;

    /** Links the next handler and returns it, so chains read left to right. */
    public Handler linkWith(Handler next) {
        this.next = next;
        return next;
    }

    public final String handle(Request request) {
        String error = check(request);
        if (error != null) {
            return error;
        }
        return next == null ? "200 OK" : next.handle(request);
    }

    /** @return an error response to stop the chain, or {@code null} to pass the request on */
    protected abstract String check(Request request);
}

class AuthHandler extends Handler {
    private final Set<String> validTokens;

    AuthHandler(Set<String> validTokens) { this.validTokens = validTokens; }

    @Override
    protected String check(Request request) {
        boolean ok = request.token() != null && validTokens.contains(request.token());
        return ok ? null : "401 Unauthorized";
    }
}

class RoleHandler extends Handler {
    @Override
    protected String check(Request request) {
        boolean adminOnly = request.path().startsWith("/admin");
        return adminOnly && !"ADMIN".equals(request.role()) ? "403 Forbidden" : null;
    }
}

class BodyHandler extends Handler {
    @Override
    protected String check(Request request) {
        return request.body() == null || request.body().isBlank() ? "400 Bad Request" : null;
    }
}
