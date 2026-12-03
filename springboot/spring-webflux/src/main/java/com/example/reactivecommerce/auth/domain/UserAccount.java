package com.example.reactivecommerce.auth.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.example.reactivecommerce.platform.security.Role;

/** A login. The password hash never leaves the auth context, and it is never logged or returned. */
public record UserAccount(UUID id, String username, String passwordHash, Set<Role> roles, UUID customerId,
                          boolean enabled, Instant createdAt) {

    public UserAccount {
        username = normalize(username);
        Objects.requireNonNull(passwordHash, "passwordHash");
        roles = Set.copyOf(roles);
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("an account needs at least one role");
        }
    }

    /** Usernames are emails: case-insensitive, so they are stored and looked up lower-cased. */
    public static String normalize(String username) {
        return Objects.requireNonNull(username, "username").strip().toLowerCase(Locale.ROOT);
    }

    public static UserAccount customer(String email, String passwordHash, UUID customerId, Instant now) {
        return new UserAccount(null, email, passwordHash, Set.of(Role.CUSTOMER), customerId, true, now);
    }

    public static UserAccount admin(String username, String passwordHash, Instant now) {
        return new UserAccount(null, username, passwordHash, Set.of(Role.ADMIN), null, true, now);
    }

    /** Keeps the hash out of accidental log lines and exception messages. */
    @Override
    public String toString() {
        return "UserAccount[id=%s, username=%s, roles=%s, customerId=%s, enabled=%s]".formatted(id, username, roles, customerId, enabled);
    }
}
