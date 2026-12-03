package com.example.reactivecommerce.auth.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.reactive.TransactionalOperator;

import com.example.reactivecommerce.auth.domain.UserAccount;
import com.example.reactivecommerce.customer.application.CustomerService;
import com.example.reactivecommerce.platform.error.RequestValidationException;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.platform.security.Role;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** The timing-safe login rule and the password policy, without infrastructure. */
class AuthServiceTest {

    private static final String DUMMY = "{bcrypt}dummy";

    private final UserAccountRepository accounts = mock(UserAccountRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final JwtTokenIssuer tokens = mock(JwtTokenIssuer.class);
    private final AuthService auth;

    AuthServiceTest() {
        when(passwords.encode(anyString())).thenReturn(DUMMY);
        auth = new AuthService(accounts, mock(CustomerService.class), passwords, tokens, mock(TransactionalOperator.class),
                Clock.systemUTC());
    }

    @Test
    void unknownUserStillPaysForOneHashComparison() {
        when(accounts.findByUsername("ghost@example.com")).thenReturn(Mono.empty());

        StepVerifier.create(auth.login("Ghost@Example.com", "whatever-password")).verifyError(BadCredentialsException.class);
        verify(passwords, times(1)).matches("whatever-password", DUMMY);
    }

    @Test
    void disabledAccountWithTheRightPasswordIsRejectedLikeAWrongPassword() {
        UserAccount disabled = new UserAccount(UUID.randomUUID(), "x@example.com", "{bcrypt}real", Set.of(Role.CUSTOMER),
                null, false, Instant.EPOCH);
        when(accounts.findByUsername("x@example.com")).thenReturn(Mono.just(disabled));
        when(passwords.matches("right-password", "{bcrypt}real")).thenReturn(true);

        StepVerifier.create(auth.login("x@example.com", "right-password")).verifyError(BadCredentialsException.class);
        verify(tokens, never()).issue(any(), any(), any(), any());
    }

    @Test
    void passwordsOverTheBcryptLimitAreRejectedBeforeHashing() {
        String tooLong = "é".repeat(40); // 40 characters but 80 bytes in UTF-8
        StepVerifier.create(auth.signup("a@example.com", "A", null, tooLong)).verifyError(RequestValidationException.class);
        verify(passwords, times(1)).encode(anyString()); // only the constructor's dummy hash
    }

    @Test
    void bootstrapIsSkippedWhenAnAdminExists() {
        when(accounts.existsWithRole("ADMIN")).thenReturn(Mono.just(true));
        StepVerifier.create(auth.bootstrapAdmin("admin@example.com", "long-enough-password")).expectNext(false).verifyComplete();
        verify(accounts, never()).insert(any());
        verify(passwords, never()).encode(eq("long-enough-password"));
    }
}
