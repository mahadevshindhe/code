package com.example.reactivecommerce.auth.api;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.reactivecommerce.auth.application.AuthService;
import com.example.reactivecommerce.auth.application.AuthService.SignupResult;
import com.example.reactivecommerce.auth.domain.UserAccount;
import com.example.reactivecommerce.platform.error.RateLimitedException;
import com.example.reactivecommerce.platform.ratelimit.RedisRateLimiter;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer;
import com.example.reactivecommerce.platform.security.JwtTokenIssuer.AccessToken;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    /** {@code toString} is overridden so the password can never end up in a log line. */
    record TokenRequest(@NotBlank @Size(max = 254) String username, @NotBlank @Size(max = 128) String password) {
        @Override
        public String toString() {
            return "TokenRequest[username=" + username + "]";
        }
    }

    record SignupRequest(@NotBlank @Email @Size(max = 254) String email,
                         @NotBlank @Size(max = 200) String fullName,
                         @Pattern(regexp = "^\\+?[0-9 ()-]{6,32}$", message = "must be a valid phone number") String phone,
                         @NotBlank @Size(max = 128) String password) {
        @Override
        public String toString() {
            return "SignupRequest[email=" + email + "]";
        }
    }

    record Me(UUID userId, String username, List<String> roles, String customerId) {
    }

    static final int ATTEMPTS_PER_USER = 5;
    static final int ATTEMPTS_PER_CLIENT = 100;
    static final Duration WINDOW = Duration.ofMinutes(1);

    private final AuthService auth;
    private final RedisRateLimiter limiter;

    AuthController(AuthService auth, RedisRateLimiter limiter) {
        this.auth = auth;
        this.limiter = limiter;
    }

    /**
     * Tokens are credentials: responses must never be cached (RFC 6749 section 5.1).
     *
     * <p>Brute-force protection runs BEFORE the password check, so a flood cannot burn bcrypt CPU.
     * There are two limits: per username (stops guessing one account's password) and per client
     * address (stops spraying many accounts from one source). Behind a proxy, configure
     * {@code server.forward-headers-strategy} so the remote address is the real client.
     */
    @PostMapping("/token")
    Mono<ResponseEntity<AccessToken>> token(@Valid @RequestBody Mono<TokenRequest> body, ServerHttpRequest request) {
        String client = request.getRemoteAddress() == null ? "unknown" : request.getRemoteAddress().getAddress().getHostAddress();
        return body.flatMap(r -> Mono.zip(
                                limiter.acquire("login:user:" + UserAccount.normalize(r.username()), ATTEMPTS_PER_USER, WINDOW),
                                limiter.acquire("login:ip:" + client, ATTEMPTS_PER_CLIENT, WINDOW))
                        .flatMap(limits -> {
                            for (var decision : List.of(limits.getT1(), limits.getT2())) {
                                if (!decision.allowed()) {
                                    return Mono.error(new RateLimitedException("Too many login attempts; try again later",
                                            decision.retryAfter()));
                                }
                            }
                            return auth.login(r.username(), r.password());
                        }))
                .map(token -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(token));
    }

    @PostMapping("/signup")
    Mono<ResponseEntity<SignupResult>> signup(@Valid @RequestBody Mono<SignupRequest> body) {
        return body.flatMap(r -> auth.signup(r.email(), r.fullName(), r.phone(), r.password()))
                .map(result -> ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(result));
    }

    /** Who am I, as the resource server sees the token. */
    @GetMapping("/me")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        return new Me(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString(JwtTokenIssuer.USERNAME_CLAIM),
                jwt.getClaimAsStringList(JwtTokenIssuer.ROLES_CLAIM), jwt.getClaimAsString(JwtTokenIssuer.CUSTOMER_ID_CLAIM));
    }
}
