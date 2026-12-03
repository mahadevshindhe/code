package com.example.reactivecommerce.platform.security;

/** Roles carried in the JWT {@code roles} claim; Spring Security sees them as {@code ROLE_<name>} authorities. */
public enum Role {
    CUSTOMER,
    ADMIN;

    public String authority() {
        return "ROLE_" + name();
    }
}
