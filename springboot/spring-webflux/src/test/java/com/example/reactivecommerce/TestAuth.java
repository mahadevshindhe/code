package com.example.reactivecommerce;

import java.util.Set;
import java.util.UUID;

import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.platform.security.Role;

/** Mints real signed tokens with the application's own issuer, so tests exercise the real validation path. */
public final class TestAuth {

    private TestAuth() {
    }

    public static String admin(JwtTokenIssuer tokens) {
        return bearer(tokens, Set.of(Role.ADMIN), null);
    }

    public static String customer(JwtTokenIssuer tokens, UUID customerId) {
        return bearer(tokens, Set.of(Role.CUSTOMER), customerId);
    }

    private static String bearer(JwtTokenIssuer tokens, Set<Role> roles, UUID customerId) {
        return "Bearer " + tokens.issue(UUID.randomUUID(), "test-" + roles + "@example.com", roles, customerId).accessToken();
    }
}
