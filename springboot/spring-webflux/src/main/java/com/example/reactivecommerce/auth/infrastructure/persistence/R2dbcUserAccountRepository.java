package com.example.reactivecommerce.auth.infrastructure.persistence;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.annotation.Id;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;

import com.example.reactivecommerce.auth.application.UserAccountRepository;
import com.example.reactivecommerce.auth.domain.UserAccount;
import com.example.reactivecommerce.platform.error.ConflictException;
import com.example.reactivecommerce.platform.security.Role;

import reactor.core.publisher.Mono;

@Repository
class R2dbcUserAccountRepository implements UserAccountRepository {

    private final SpringDataUserAccountRepository repository;

    R2dbcUserAccountRepository(SpringDataUserAccountRepository repository) {
        this.repository = repository;
    }

    @Override
    public Mono<UserAccount> findByUsername(String username) {
        return repository.findByUsername(username).map(R2dbcUserAccountRepository::toDomain);
    }

    @Override
    public Mono<UserAccount> insert(UserAccount a) {
        String roles = a.roles().stream().map(Role::name).sorted().collect(Collectors.joining(","));
        return repository.save(new UserAccountEntity(null, a.username(), a.passwordHash(), roles, a.customerId(), a.enabled(), a.createdAt()))
                .map(R2dbcUserAccountRepository::toDomain)
                .onErrorMap(DuplicateKeyException.class, e -> new ConflictException("An account for '%s' already exists".formatted(a.username()), e));
    }

    @Override
    public Mono<Boolean> existsWithRole(String role) {
        return repository.existsWithRole(role);
    }

    private static UserAccount toDomain(UserAccountEntity e) {
        return new UserAccount(e.id(), e.username(), e.passwordHash(),
                Arrays.stream(e.roles().split(",")).map(Role::valueOf).collect(Collectors.toSet()),
                e.customerId(), e.enabled(), e.createdAt());
    }
}

@Table("user_accounts")
record UserAccountEntity(@Id UUID id, String username, String passwordHash, String roles, UUID customerId,
                         boolean enabled, Instant createdAt) {
}

interface SpringDataUserAccountRepository extends ReactiveCrudRepository<UserAccountEntity, UUID> {

    Mono<UserAccountEntity> findByUsername(String username);

    // Roles are a comma list: match the whole token, so 'ADMIN' never matches e.g. 'SUPERADMIN'
    @Query("SELECT EXISTS (SELECT 1 FROM user_accounts WHERE :role = ANY (string_to_array(roles, ',')))")
    Mono<Boolean> existsWithRole(String role);
}
