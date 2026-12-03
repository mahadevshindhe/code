package com.example.reactivecommerce.auth.application;

import com.example.reactivecommerce.auth.domain.UserAccount;

import reactor.core.publisher.Mono;

public interface UserAccountRepository {

    /** @param username already normalized */
    Mono<UserAccount> findByUsername(String username);

    /** Fails with ConflictException if the username is taken. */
    Mono<UserAccount> insert(UserAccount account);

    Mono<Boolean> existsWithRole(String role);
}
