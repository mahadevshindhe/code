package com.example.reactivecommerce.platform.security;

import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

/** Reads the caller's identity from the validated token. */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** The caller's customer id. AccessDeniedException (403) if the token is not a customer's. */
    public static UUID customerId(Jwt jwt) {
        String id = jwt.getClaimAsString(JwtTokenIssuer.CUSTOMER_ID_CLAIM);
        if (id == null) {
            throw new AccessDeniedException("Only customers can do this");
        }
        return UUID.fromString(id);
    }

    public static UUID customerIdOrNull(Jwt jwt) {
        String id = jwt.getClaimAsString(JwtTokenIssuer.CUSTOMER_ID_CLAIM);
        return id == null ? null : UUID.fromString(id);
    }

    public static boolean isAdmin(Jwt jwt) {
        var roles = jwt.getClaimAsStringList(JwtTokenIssuer.ROLES_CLAIM);
        return roles != null && roles.contains(Role.ADMIN.name());
    }
}
