package com.example.reactivecommerce.customer.api;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.platform.security.Role;

/**
 * Ownership rule for {@code @PreAuthorize("@customerAccess.isSelfOrAdmin(authentication, #id)")}.
 * Without it, any logged-in customer could read or edit another customer by changing the id in
 * the URL (IDOR / broken object-level authorization, OWASP API1).
 */
@Component("customerAccess")
public class CustomerAccess {

    public boolean isSelfOrAdmin(Authentication authentication, UUID customerId) {
        if (authentication == null || customerId == null) {
            return false;
        }
        if (authentication.getAuthorities().stream().anyMatch(a -> Role.ADMIN.authority().equals(a.getAuthority()))) {
            return true;
        }
        return authentication.getPrincipal() instanceof Jwt jwt
                && customerId.toString().equals(jwt.getClaimAsString(JwtTokenIssuer.CUSTOMER_ID_CLAIM));
    }
}
