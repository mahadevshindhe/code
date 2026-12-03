package com.example.reactivecommerce.auth.application;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.example.reactivecommerce.auth.domain.UserAccount;
import com.example.reactivecommerce.customer.application.CustomerService;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer.AccessToken;
import com.example.reactivecommerce.platform.web.RequestParams;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Login and signup.
 *
 * <p><b>Password hashing is deliberately slow</b> (bcrypt, about 100 ms of CPU). Run on a Netty
 * event loop, it would stall every connection that loop serves. It therefore runs on
 * {@code boundedElastic}, the scheduler for work that occupies a thread for a long time.
 * {@code parallel} is sized to the CPU count and meant for short tasks, so long hashes there would
 * delay timers and other short tasks.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final int BCRYPT_MAX_BYTES = 72; // bcrypt ignores (Spring Security rejects) anything longer

    private final UserAccountRepository accounts;
    private final CustomerService customers;
    private final PasswordEncoder passwords;
    private final JwtTokenIssuer tokens;
    private final TransactionalOperator transactional;
    private final Clock clock;
    private final String dummyHash;

    public AuthService(UserAccountRepository accounts, CustomerService customers, PasswordEncoder passwords,
                       JwtTokenIssuer tokens, TransactionalOperator transactional, Clock clock) {
        this.accounts = accounts;
        this.customers = customers;
        this.passwords = passwords;
        this.tokens = tokens;
        this.transactional = transactional;
        this.clock = clock;
        this.dummyHash = passwords.encode("timing-equalizer-not-a-real-password"); // once, at startup
    }

    public record SignupResult(java.util.UUID customerId, AccessToken token) {
    }

    /**
     * Exactly one hash comparison on every path: unknown user, disabled account and wrong
     * password all take the same time and give the same error. A missing account cannot be told
     * apart from a wrong password, by the message or by the response time.
     */
    public Mono<AccessToken> login(String username, String password) {
        return accounts.findByUsername(UserAccount.normalize(username))
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty())
                .flatMap(found -> verify(password, found.map(UserAccount::passwordHash).orElse(dummyHash))
                        .flatMap(matches -> matches && found.isPresent() && found.get().enabled()
                                ? Mono.just(found.get())
                                : Mono.error(new BadCredentialsException("Invalid username or password"))))
                .map(this::issue);
    }

    /**
     * Creates the customer (customer context) and its login (auth context) in ONE database
     * transaction. Both contexts share the Postgres connection factory, and that is what makes this
     * simple in a modular monolith. Split into services, it would need a saga.
     */
    public Mono<SignupResult> signup(String email, String fullName, String phone, String password) {
        return checkPasswordPolicy(password)
                .then(hash(password))
                .flatMap(hash -> customers.register(email, fullName, phone)
                        .flatMap(customer -> accounts.insert(UserAccount.customer(customer.email(), hash, customer.id(), clock.instant())))
                        .as(transactional::transactional))
                .doOnNext(account -> log.info("Signed up customer {}", account.customerId()))
                .map(account -> new SignupResult(account.customerId(), issue(account)));
    }

    /** Creates the first admin if no admin exists yet. Idempotent across restarts and instances. */
    public Mono<Boolean> bootstrapAdmin(String username, String password) {
        return accounts.existsWithRole("ADMIN")
                .flatMap(exists -> exists ? Mono.just(false)
                        : checkPasswordPolicy(password)
                                .then(hash(password))
                                .flatMap(hash -> accounts.insert(UserAccount.admin(username, hash, clock.instant())))
                                .thenReturn(true));
    }

    private Mono<Void> checkPasswordPolicy(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            return Mono.error(RequestParams.invalid("password", "must be at least %d characters".formatted(MIN_PASSWORD_LENGTH)));
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            return Mono.error(RequestParams.invalid("password", "must be at most %d bytes in UTF-8".formatted(BCRYPT_MAX_BYTES)));
        }
        return Mono.empty();
    }

    private Mono<String> hash(String password) {
        return Mono.fromCallable(() -> passwords.encode(password)).subscribeOn(Schedulers.boundedElastic());
    }

    private Mono<Boolean> verify(String password, String hash) {
        return Mono.fromCallable(() -> passwords.matches(password, hash)).subscribeOn(Schedulers.boundedElastic());
    }

    private AccessToken issue(UserAccount account) {
        return tokens.issue(account.id(), account.username(), account.roles(), account.customerId());
    }
}
