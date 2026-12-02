# Spring Boot Security: Notes for Java Solution Architects

> Scope: Spring Boot 3.x / 4.x with Spring Security 6.x / 7.x (servlet stack first, reactive differences called out).
> Visual summary: see [Spring Security.png](./Spring%20Security.png).

---

## Contents

1. [Mental model](#1-mental-model)
2. [Core architecture: the filter chain](#2-core-architecture-the-filter-chain)
3. [Authentication](#3-authentication)
4. [Authorization](#4-authorization)
5. [Password storage](#5-password-storage)
6. [Session vs. stateless (JWT)](#6-session-vs-stateless-jwt)
7. [OAuth2 / OIDC](#7-oauth2--oidc)
8. [Microservices security architecture](#8-microservices-security-architecture)
9. [Web protections: CSRF, CORS, headers](#9-web-protections-csrf-cors-headers)
10. [Method security](#10-method-security)
11. [Reactive (WebFlux) security](#11-reactive-webflux-security)
12. [Testing security](#12-testing-security)
13. [Version migration notes (5 → 6 → 7)](#13-version-migration-notes-5--6--7)
14. [Architect's checklist and anti-patterns](#14-architects-checklist-and-anti-patterns)
15. [Interview questions](#15-interview-questions)

---

## 1. Mental model

Spring Security answers three questions for every request:

| Question | Concept | Key types |
|---|---|---|
| Who are you? | **Authentication** | `Authentication`, `AuthenticationManager`, `AuthenticationProvider`, `UserDetailsService` |
| What may you do? | **Authorization** | `AuthorizationManager`, `GrantedAuthority`, `@PreAuthorize` |
| How is the app protected from web attacks? | **Exploit protection** | CSRF, CORS, security headers, session fixation |

Everything is built from **servlet filters**. Spring Security does nothing magical inside your controllers: it intercepts the request before the `DispatcherServlet`, establishes a `SecurityContext`, and makes access decisions.

---

## 2. Core architecture: the filter chain

```mermaid
flowchart LR
    Client([Client]) -->|HTTP request| SC[Servlet Container<br/>Filter Chain]
    subgraph SC_Filters[Servlet container filters]
        F1[Other filters] --> DFP[DelegatingFilterProxy<br/>'springSecurityFilterChain']
    end
    SC --> F1
    DFP --> FCP[FilterChainProxy]
    FCP -->|first matching chain| SFC1[SecurityFilterChain #1<br/>/api/**]
    FCP -.->|else| SFC2[SecurityFilterChain #2<br/>/**]
    subgraph Chain[SecurityFilterChain filters, in order]
        direction TB
        A[SecurityContextHolderFilter] --> B[HeaderWriterFilter]
        B --> C[CorsFilter]
        C --> D[CsrfFilter]
        D --> E[LogoutFilter]
        E --> G[Authentication filters<br/>UsernamePassword / BearerToken / OAuth2Login]
        G --> H[RequestCacheAwareFilter]
        H --> I[AnonymousAuthenticationFilter]
        I --> J[ExceptionTranslationFilter]
        J --> K[AuthorizationFilter]
    end
    SFC1 --> A
    K --> DS[DispatcherServlet<br/>Controllers]
```

**Key points**

- `DelegatingFilterProxy` bridges the servlet container lifecycle and the Spring `ApplicationContext`.
- `FilterChainProxy` holds a list of `SecurityFilterChain` beans and picks the **first** whose `securityMatcher` matches. Order them with `@Order`; put the most specific first.
- `ExceptionTranslationFilter` converts `AuthenticationException` → `AuthenticationEntryPoint` (401 / redirect to login) and `AccessDeniedException` → `AccessDeniedHandler` (403).
- `AuthorizationFilter` (replaced `FilterSecurityInterceptor` in 6.x) uses `AuthorizationManager`.
- Debug the chain with `@EnableWebSecurity(debug = true)` (never in production) or `logging.level.org.springframework.security=TRACE`.

### Minimal modern configuration

```java
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain apiChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/api/**")
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/public/**").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().authenticated())
            .oauth2ResourceServer(rs -> rs.jwt(Customizer.withDefaults()))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable()); // stateless bearer-token API only
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain webChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/css/**", "/error").permitAll()
                .anyRequest().authenticated())
            .oauth2Login(Customizer.withDefaults())
            .logout(l -> l.logoutSuccessUrl("/"));
        return http.build();
    }
}
```

> `WebSecurityConfigurerAdapter` was removed in 6.0. Configuration is component-based: expose `SecurityFilterChain`, `UserDetailsService`, `PasswordEncoder`, `AuthenticationManager` beans.

---

## 3. Authentication

### Components

```mermaid
classDiagram
    class AuthenticationManager {
        <<interface>>
        +authenticate(Authentication) Authentication
    }
    class ProviderManager {
        -List~AuthenticationProvider~ providers
        -AuthenticationManager parent
    }
    class AuthenticationProvider {
        <<interface>>
        +authenticate(Authentication) Authentication
        +supports(Class) boolean
    }
    class DaoAuthenticationProvider
    class JwtAuthenticationProvider
    class UserDetailsService {
        <<interface>>
        +loadUserByUsername(String) UserDetails
    }
    class PasswordEncoder {
        <<interface>>
    }
    AuthenticationManager <|.. ProviderManager
    ProviderManager o--> AuthenticationProvider
    AuthenticationProvider <|.. DaoAuthenticationProvider
    AuthenticationProvider <|.. JwtAuthenticationProvider
    DaoAuthenticationProvider --> UserDetailsService
    DaoAuthenticationProvider --> PasswordEncoder
```

### Username/password flow

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant F as UsernamePasswordAuthenticationFilter
    participant PM as ProviderManager
    participant P as DaoAuthenticationProvider
    participant U as UserDetailsService
    participant E as PasswordEncoder
    participant S as SecurityContextRepository

    C->>F: POST /login (username, password)
    F->>PM: authenticate(UsernamePasswordAuthenticationToken - unauthenticated)
    PM->>P: supports()? then authenticate()
    P->>U: loadUserByUsername(username)
    U-->>P: UserDetails (hash, authorities, flags)
    P->>E: matches(raw, hash)
    E-->>P: true
    P-->>PM: Authentication (authenticated, authorities)
    PM-->>F: Authentication
    F->>F: SecurityContextHolder.setContext(...)
    F->>S: saveContext (HttpSession)
    F-->>C: 302 to saved request / success handler
```

### SecurityContext

- `SecurityContextHolder` → `SecurityContext` → `Authentication` (principal, credentials, authorities, details).
- Default strategy is `ThreadLocal` (`MODE_THREADLOCAL`). For `@Async`/executors use `DelegatingSecurityContextExecutor` / `DelegatingSecurityContextAsyncTaskExecutor`. `MODE_INHERITABLETHREADLOCAL` is risky with thread pools.
- **6.x change:** the context is no longer saved automatically. `SecurityContextHolderFilter` only loads it; authentication code must call `SecurityContextRepository.saveContext()` explicitly (built-in filters do).
- Virtual threads (Java 21+): `ThreadLocal` still works per virtual thread; just propagate context explicitly across task boundaries.

### Authentication mechanisms

| Mechanism | Use when | Notes |
|---|---|---|
| Form login | Server-rendered apps | Session + CSRF |
| HTTP Basic | Internal tools, simple service calls | Always over TLS; no logout |
| OAuth2 Login / OIDC | SSO with an IdP (Entra ID, Okta, Keycloak) | Authorization Code + PKCE |
| Resource Server (JWT / opaque) | REST APIs | Stateless, bearer tokens |
| X.509 / mTLS | Service-to-service, zero-trust | Often terminated at mesh/gateway |
| SAML 2.0 | Legacy enterprise SSO | `spring-security-saml2-service-provider` |
| LDAP / AD | Corporate directories | `LdapAuthenticationProvider`, `ActiveDirectoryLdapAuthenticationProvider` |
| Passkeys / WebAuthn | Passwordless | Built-in since 6.4 |
| One-Time Token (magic link) | Passwordless email login | Built-in since 6.4 |
| Multi-factor | High-assurance flows | Native MFA support added in 7.0; otherwise delegate MFA to the IdP |

---

## 4. Authorization

### Decision flow

```mermaid
flowchart TD
    R[Request reaches AuthorizationFilter] --> M{Match request<br/>against rules in order}
    M -->|permitAll| ALLOW[Proceed]
    M -->|authenticated / hasRole / access| AM[AuthorizationManager.check]
    AM -->|granted| ALLOW
    AM -->|denied| ANON{Anonymous user?}
    ANON -->|yes| EP[AuthenticationEntryPoint<br/>401 or redirect to login]
    ANON -->|no| ADH[AccessDeniedHandler<br/>403]
    ALLOW --> CTRL[Controller]
    CTRL --> MS{Method security<br/>@PreAuthorize}
    MS -->|granted| SVC[Service logic]
    MS -->|denied| ADH
```

### Roles vs. authorities

- A **`GrantedAuthority`** is any string permission, e.g. `orders:read`, `SCOPE_orders.read`.
- A **role** is an authority with the `ROLE_` prefix. `hasRole("ADMIN")` checks `ROLE_ADMIN`; `hasAuthority("ROLE_ADMIN")` is equivalent.
- JWT scopes are mapped to `SCOPE_xxx` by default. Customize with `JwtAuthenticationConverter` / `JwtGrantedAuthoritiesConverter` (e.g. map Keycloak `realm_access.roles` or Entra ID `roles`).
- `RoleHierarchy` bean: `ROLE_ADMIN > ROLE_MANAGER > ROLE_USER`.

### Authorization models

| Model | Spring implementation |
|---|---|
| RBAC | `hasRole`, `RoleHierarchy` |
| Permission/scope-based | `hasAuthority("orders:write")`, scopes |
| ABAC (attributes) | SpEL in `@PreAuthorize`, custom `AuthorizationManager` |
| Domain object (ownership) | `@PostAuthorize("returnObject.owner == authentication.name")`, `PermissionEvaluator`, ACL module |
| Externalized policy | Custom `AuthorizationManager` calling OPA / Cedar / OpenFGA |

Rule ordering matters: `requestMatchers` are evaluated top-down, first match wins. Always end with `anyRequest().authenticated()` or `denyAll()` (deny by default).

---

## 5. Password storage

- Use `PasswordEncoderFactories.createDelegatingPasswordEncoder()`. It stores `{bcrypt}$2a$10$...` so you can migrate algorithms over time.
- Preferred: **BCrypt** (default), **Argon2**, **SCrypt**, **PBKDF2** (FIPS environments).
- Tune work factor so a hash takes about 1 second on your hardware for login, less for high-throughput systems.
- Implement `UserDetailsPasswordService` to transparently upgrade hashes on successful login.
- Never `NoOpPasswordEncoder` outside tests. Enable compromised-password checks (`HaveIBeenPwnedRestApiPasswordChecker`, 6.3+) for sign-up flows.

---

## 6. Session vs. stateless (JWT)

| Aspect | Server session (cookie) | Stateless JWT (bearer) |
|---|---|---|
| State | Server (or Spring Session in Redis/JDBC) | In the token |
| Revocation | Easy: invalidate session | Hard: short TTL, refresh tokens, deny-list, or introspection |
| Horizontal scaling | Needs sticky sessions or shared store | Trivial |
| CSRF | Required | Not needed if token not stored in cookie |
| XSS exposure | `HttpOnly` cookie protects it | Token in JS storage is exposed |
| Best for | Browser apps, BFF | Service-to-service, mobile, public APIs |

**Architect recommendation for SPAs:** use the **Backend-for-Frontend (BFF)** pattern. The browser holds only an `HttpOnly`, `Secure`, `SameSite` session cookie; the BFF (Spring Cloud Gateway + `oauth2Login` + `TokenRelay`) holds the access/refresh tokens and calls the APIs. This avoids storing tokens in browser JS.

### JWT validation in a resource server

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant BF as BearerTokenAuthenticationFilter
    participant JP as JwtAuthenticationProvider
    participant JD as JwtDecoder (Nimbus)
    participant IdP as Authorization Server (JWKS)

    C->>BF: GET /api/orders, Authorization: Bearer eyJ...
    BF->>JP: authenticate(BearerTokenAuthenticationToken)
    JP->>JD: decode(token)
    JD->>IdP: GET /.well-known/jwks.json (cached, refreshed on unknown kid)
    IdP-->>JD: public keys
    JD->>JD: verify signature, exp, nbf, iss, aud
    JD-->>JP: Jwt
    JP->>JP: JwtAuthenticationConverter → authorities
    JP-->>BF: JwtAuthenticationToken
    BF-->>C: proceeds to controller (or 401 + WWW-Authenticate)
```

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: https://idp.example.com/realms/acme
          audiences: orders-api        # Boot 3.1+
```

Always validate **audience**: a token issued for another API must not be accepted.

---

## 7. OAuth2 / OIDC

### Roles

- **Resource Owner**: the user.
- **Client**: the app requesting access (`spring-boot-starter-oauth2-client`).
- **Authorization Server**: issues tokens (Keycloak, Entra ID, Okta, Auth0, or **Spring Authorization Server**).
- **Resource Server**: the API validating tokens (`spring-boot-starter-oauth2-resource-server`).

OAuth2 is **authorization** (delegated access). **OIDC** adds **authentication**: an ID token, the `userinfo` endpoint, and standard claims.

### Grant types (OAuth 2.1 view)

| Grant | Use | Status |
|---|---|---|
| Authorization Code + PKCE | Users in web/mobile/SPA | Recommended |
| Client Credentials | Machine-to-machine | Recommended |
| Refresh Token | Renew access tokens | Rotate them for public clients |
| Device Code | TVs, CLIs | Supported |
| Token Exchange (RFC 8693) | Propagate identity across services with down-scoping | Supported in Spring Security 6.3+ |
| Implicit | — | Removed in OAuth 2.1, do not use |
| Password (ROPC) | — | Removed in OAuth 2.1, do not use |

### Authorization Code + PKCE

```mermaid
sequenceDiagram
    autonumber
    actor U as User (Browser)
    participant App as Spring Boot Client / BFF
    participant AS as Authorization Server
    participant RS as Resource Server API

    U->>App: GET /orders
    App-->>U: 302 to AS /authorize?response_type=code&client_id&redirect_uri&scope=openid&state&code_challenge
    U->>AS: Login (+ MFA) and consent
    AS-->>U: 302 to redirect_uri?code=xyz&state
    U->>App: GET /login/oauth2/code/idp?code=xyz&state
    App->>App: verify state
    App->>AS: POST /token (code, code_verifier, client auth)
    AS-->>App: access_token, id_token, refresh_token
    App->>App: validate id_token, create session (OidcUser)
    App->>RS: GET /api/orders, Bearer access_token
    RS-->>App: 200 data
    App-->>U: page (session cookie only)
```

### Calling downstream APIs

- Servlet: `RestClient` + `OAuth2ClientHttpRequestInterceptor` (6.4+) or `WebClient` with `ServletOAuth2AuthorizedClientExchangeFilterFunction`.
- `OAuth2AuthorizedClientManager` handles token acquisition and refresh for client-credentials and user tokens.

### Spring Authorization Server

Use it when you must host your own IdP (multi-tenant SaaS, custom claims, air-gapped). Otherwise prefer a managed IdP: running an authorization server means owning key rotation, MFA, account recovery, and compliance.

---

## 8. Microservices security architecture

```mermaid
flowchart LR
    subgraph Edge
        U([Browser / Mobile]) -->|HTTPS| WAF[WAF / CDN]
        WAF --> GW[API Gateway / BFF<br/>Spring Cloud Gateway<br/>oauth2Login, TokenRelay,<br/>rate limiting]
    end
    GW <-->|OIDC| IDP[(Identity Provider<br/>Entra ID / Keycloak / Okta)]
    subgraph Mesh[Internal network / Service mesh - mTLS]
        GW -->|Bearer JWT| S1[Order Service<br/>Resource Server]
        GW -->|Bearer JWT| S2[Customer Service<br/>Resource Server]
        S1 -->|Token Exchange or<br/>Client Credentials JWT| S3[Payment Service<br/>Resource Server]
    end
    S1 -.->|JWKS| IDP
    S2 -.->|JWKS| IDP
    S3 -.->|JWKS| IDP
    S1 --> DB1[(Orders DB)]
    S3 --> V[(Secrets Vault<br/>Azure Key Vault / HashiCorp)]
```

**Design principles**

- **Zero trust**: every service validates the token itself; do not trust "it came through the gateway". Gateway handles coarse checks (authenticated, rate limits), services handle fine-grained authorization.
- **Identity propagation**: forward the user token (TokenRelay) or, better, use **Token Exchange** to get a down-scoped token for each hop. For pure system calls use **client credentials**.
- **Transport**: mTLS between services (Istio/Linkerd or Spring SSL bundles).
- **Secrets**: no secrets in `application.yml` or images; use Vault / cloud key vault / Kubernetes secrets with external-secrets; rotate keys.
- **Observability**: emit authentication/authorization events (`AuthenticationSuccessEvent`, `AuthorizationDeniedEvent`) to audit logs/SIEM; Micrometer observations are built in from 6.0.
- **Multi-tenancy**: `JwtIssuerAuthenticationManagerResolver` to accept tokens from several issuers; tenant ID claim checked in authorization.

---

## 9. Web protections: CSRF, CORS, headers

### CSRF

- Enabled by default for unsafe methods (POST, PUT, PATCH, DELETE).
- Needed when the browser **automatically** sends credentials (session cookies, Basic). Safe to disable only for pure stateless bearer-token APIs.
- SPAs: `CookieCsrfTokenRepository.withHttpOnlyFalse()` + read `XSRF-TOKEN`, send `X-XSRF-TOKEN`. 6.x uses BREACH-safe masked tokens (`XorCsrfTokenRequestAttributeHandler`); Spring Security 6.4+ offers `csrf.spa()` to configure this correctly.
- `SameSite=Lax/Strict` cookies reduce but do not replace CSRF protection.

### CORS

- Configure via `http.cors(...)` + a `CorsConfigurationSource` bean so preflight `OPTIONS` requests are processed **before** authentication.
- Never combine `allowedOrigins("*")` with `allowCredentials(true)`.

### Security headers (defaults)

`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Strict-Transport-Security` (HTTPS only), `Cache-Control: no-cache, no-store`, `X-XSS-Protection: 0`. Add a **Content-Security-Policy** yourself; it is not set by default.

### Session protections

Session fixation protection (`changeSessionId`) on by default, concurrent session control (`maximumSessions`), secure cookie flags via `server.servlet.session.cookie.*`.

---

## 10. Method security

Enable with `@EnableMethodSecurity` (replaces `@EnableGlobalMethodSecurity`; pre/post annotations on by default).

```java
@PreAuthorize("hasAuthority('SCOPE_orders.write')")
public Order create(OrderRequest r) { ... }

@PostAuthorize("returnObject.customerId == authentication.name")
public Order find(Long id) { ... }

@PreFilter("filterObject.owner == authentication.name")
public void bulkUpdate(List<Order> orders) { ... }

@PreAuthorize("@orderSecurity.canApprove(#id, authentication)")
public void approve(Long id) { ... }
```

- Implemented by AOP proxies: **self-invocation bypasses security** (same as `@Transactional`), and it only works on Spring beans.
- Also supports `@Secured`, JSR-250 (`@RolesAllowed`), meta-annotations with templates (6.3+), and `@AuthorizeReturnObject` / `@HandleAuthorizationDenied` for field-level masking.
- Prefer method security on the **service layer** so it protects every entry point (REST, messaging, scheduled jobs).

---

## 11. Reactive (WebFlux) security

| Servlet | Reactive |
|---|---|
| `@EnableWebSecurity` | `@EnableWebFluxSecurity` |
| `SecurityFilterChain` / `HttpSecurity` | `SecurityWebFilterChain` / `ServerHttpSecurity` |
| `SecurityContextHolder` (ThreadLocal) | `ReactiveSecurityContextHolder` (Reactor `Context`) |
| `UserDetailsService` | `ReactiveUserDetailsService` |
| `@EnableMethodSecurity` | `@EnableReactiveMethodSecurity` (methods must return `Mono`/`Flux`) |

Never call `SecurityContextHolder` in reactive code; read via `ReactiveSecurityContextHolder.getContext()`.

---

## 12. Testing security

- `spring-security-test`: `@WithMockUser`, `@WithUserDetails`, custom `@WithSecurityContext` annotations.
- MockMvc post-processors: `.with(jwt().authorities(...))`, `.with(oidcLogin())`, `.with(csrf())`, `.with(httpBasic(...))`.
- `WebTestClient`: `mutateWith(mockJwt())`.
- Test **negative** cases: 401 without token, 403 with wrong scope, wrong audience rejected, CSRF missing → 403.
- Integration: Testcontainers with Keycloak to test real token flows.

---

## 13. Version migration notes (5 → 6 → 7)

| Change | Since |
|---|---|
| `WebSecurityConfigurerAdapter` removed; use `SecurityFilterChain` beans | 6.0 |
| `authorizeRequests` → `authorizeHttpRequests`; `AuthorizationManager` replaces `AccessDecisionManager`/voters | 6.0 |
| `antMatchers`/`mvcMatchers` → `requestMatchers` | 6.0 |
| `@EnableGlobalMethodSecurity` → `@EnableMethodSecurity` | 6.0 (deprecated 5.6) |
| Explicit `SecurityContextRepository` saving | 6.0 |
| `javax.*` → `jakarta.*` (Boot 3) | 6.0 |
| Lambda DSL only; `and()` chaining removed | 7.0 |
| `PathPatternRequestMatcher` as the default request matcher | 7.0 |
| Passkeys, one-time-token login | 6.4 |

Spring Boot 4 pairs with Spring Security 7 and requires Java 17+ (Jakarta EE 11).

---

## 14. Architect's checklist and anti-patterns

### Checklist

- [ ] Deny by default; explicit `permitAll` allowlist.
- [ ] TLS everywhere, HSTS enabled, mTLS internally where feasible.
- [ ] Centralized IdP with OIDC; MFA enforced at the IdP.
- [ ] Access tokens short-lived (5–15 min); refresh tokens rotated; audience validated.
- [ ] Tokens never in browser `localStorage`; BFF for SPAs.
- [ ] Fine-grained authorization in services (method security), coarse at gateway.
- [ ] Passwords via `DelegatingPasswordEncoder` (BCrypt/Argon2).
- [ ] Secrets in a vault; key rotation automated.
- [ ] Actuator endpoints secured or on a separate management port; only `health`/`info` exposed publicly.
- [ ] Audit authentication and authorization events; alert on anomalies.
- [ ] Dependency scanning (OWASP Dependency-Check, Snyk); keep Spring Security patched.
- [ ] Rate limiting and account lockout to resist credential stuffing.
- [ ] Security tests in CI for every endpoint's 401/403 behavior.

### Anti-patterns

- Disabling CSRF on a cookie/session app "because it was failing".
- Custom JWT parsing / signature code instead of `JwtDecoder`.
- Using `HS256` shared secrets across many services (any service can mint tokens). Prefer `RS256`/`ES256` with JWKS.
- Putting authorization only at the API gateway.
- Long-lived JWTs with no revocation strategy.
- Storing roles only in the token for permissions that change often (stale until expiry).
- Exposing stack traces / detailed auth errors to clients.
- `permitAll()` on `/error` missing, which turns 404/500 into confusing 401s (or the reverse: everything under `/error` leaking data).

---

## 15. Interview questions

### Fundamentals

1. **What is the difference between authentication and authorization?**
   Authentication verifies identity (who you are); authorization decides access (what you may do). Spring handles them with `AuthenticationManager` and `AuthorizationManager` respectively.

2. **How does Spring Security plug into a Spring Boot application?**
   Through a servlet filter: `DelegatingFilterProxy` → `FilterChainProxy` → one or more `SecurityFilterChain`s. Boot auto-configures a default chain (form + Basic login, generated user) when `spring-boot-starter-security` is on the classpath and no `SecurityFilterChain` bean is defined.

3. **Explain `AuthenticationManager`, `ProviderManager` and `AuthenticationProvider`.**
   `AuthenticationManager` is the API; `ProviderManager` is the usual implementation, iterating `AuthenticationProvider`s whose `supports()` matches the token type, optionally falling back to a parent manager.

4. **What is the `SecurityContextHolder` and how is it stored?**
   Holds the `SecurityContext` for the current execution, `ThreadLocal` by default. Persisted between requests by a `SecurityContextRepository` (HTTP session by default, or nothing for stateless).

5. **`hasRole` vs `hasAuthority`?**
   `hasRole("X")` checks the authority `ROLE_X`; `hasAuthority` checks the exact string.

6. **Why is `WebSecurityConfigurerAdapter` gone and what replaces it?**
   Removed in 6.0 in favor of component-based configuration: declare `SecurityFilterChain` beans and other components (`UserDetailsService`, `PasswordEncoder`). It is more composable and testable.

7. **Which `PasswordEncoder` would you choose and why?**
   `DelegatingPasswordEncoder` with BCrypt (or Argon2): adaptive, salted, and the `{id}` prefix allows migrating algorithms.

### Intermediate

8. **When can you disable CSRF?**
   Only when the browser does not automatically send credentials, i.e. stateless APIs authenticated with bearer tokens in the `Authorization` header. Never for cookie/session-based apps.

9. **What happens when an unauthenticated user hits a protected URL?**
   `AuthorizationFilter` throws `AccessDeniedException`; `ExceptionTranslationFilter` sees an anonymous user, saves the request in the `RequestCache`, and calls the `AuthenticationEntryPoint` (redirect to login or 401). An authenticated user gets the `AccessDeniedHandler` (403).

10. **How do you configure multiple security chains (e.g. API + web UI)?**
    Several `SecurityFilterChain` beans with `securityMatcher` and `@Order`; the first matching chain handles the request.

11. **How does `@PreAuthorize` work and what are its pitfalls?**
    AOP interceptor evaluating SpEL before invocation. Pitfalls: self-invocation bypasses it, only on Spring-managed beans, needs `@EnableMethodSecurity`, and complex SpEL is hard to test (move logic into a bean: `@orderSecurity.canEdit(...)`).

12. **How do you propagate the security context to async threads?**
    `DelegatingSecurityContextExecutor`/`DelegatingSecurityContextAsyncTaskExecutor`, or `SecurityContextHolder` strategy changes; in reactive code use the Reactor `Context`.

13. **How do you configure CORS correctly with Spring Security?**
    `http.cors(...)` with a `CorsConfigurationSource` so preflights are handled before auth; explicit origins when credentials are allowed.

14. **How do you map JWT claims to authorities?**
    Provide a `JwtAuthenticationConverter` with a custom `JwtGrantedAuthoritiesConverter` (claim name, prefix) or a full custom `Converter<Jwt, AbstractAuthenticationToken>`.

15. **How do you test secured endpoints?**
    `spring-security-test`: `@WithMockUser`, MockMvc `jwt()`, `csrf()`, `oidcLogin()`; plus negative tests for 401/403.

### OAuth2 / OIDC / tokens

16. **OAuth2 vs OIDC?**
    OAuth2 is delegated authorization (access tokens). OIDC is an identity layer on top: ID token (JWT about the user), `userinfo`, discovery, standard scopes like `openid profile email`.

17. **Why PKCE, and why is the implicit flow deprecated?**
    PKCE binds the authorization code to the client that started the flow (code verifier/challenge), preventing code interception. Implicit returned tokens in the URL fragment (leaks via history/referrer, no refresh) and is removed in OAuth 2.1.

18. **JWT vs opaque tokens?**
    JWT: self-contained, validated locally via JWKS, fast, but hard to revoke and can leak claims. Opaque: requires introspection call (latency, coupling), but instant revocation and no data exposure. Hybrid: opaque at the edge, JWT internally (phantom token pattern).

19. **How do you revoke a JWT?**
    Short expiry + refresh token rotation; a deny-list (by `jti`) in a distributed cache for urgent cases; or switch sensitive APIs to introspection.

20. **What claims must a resource server validate?**
    Signature (against JWKS, correct `alg`), `exp`/`nbf` with clock skew, `iss`, `aud`; optionally `azp`, scopes, tenant.

21. **Client credentials vs token relay vs token exchange for service-to-service calls?**
    Client credentials: the service acts as itself (no user). Token relay: forwards the user token (simple, but over-privileged and audience-mismatched). Token exchange: obtains a new down-scoped token for the target audience while preserving user identity: the best practice for zero trust.

22. **Where should a SPA store tokens?**
    Ideally nowhere: use a BFF that keeps tokens server-side and gives the browser an `HttpOnly` `SameSite` session cookie. If unavoidable, in memory only, never `localStorage`.

23. **When would you use Spring Authorization Server rather than Keycloak/Entra ID?**
    When you need deep customization embedded in a Spring ecosystem, multi-tenant SaaS issuance, or cannot use external IdPs. Otherwise a managed IdP reduces operational and compliance burden.

### Architect-level / design

24. **Design security for a microservices platform with web, mobile and partner APIs.**
    Central IdP (OIDC, MFA); WAF + gateway (rate limiting, coarse auth); BFF for web; Auth Code + PKCE for mobile; client credentials (or mTLS-bound tokens) for partners; each service is a resource server validating `aud`; token exchange between services; mTLS mesh; vault for secrets; centralized audit. Draw the diagram in section 8.

25. **Gateway-only authorization vs per-service authorization?**
    Gateway-only is a single point of failure and violates zero trust (lateral movement). Do coarse checks at the gateway and fine-grained, domain-aware checks in each service.

26. **How would you implement multi-tenant security?**
    Tenant claim in the token; `JwtIssuerAuthenticationManagerResolver` for issuer-per-tenant; tenant checks in `AuthorizationManager`/method security; data isolation (row-level security, schema/db per tenant) enforced independently of the UI.

27. **How do you handle fine-grained, frequently changing permissions?**
    Keep tokens coarse (identity + roles); evaluate fine-grained permissions at request time via a policy engine (OPA, OpenFGA/ReBAC, Cedar) behind a custom `AuthorizationManager`, with caching.

28. **Session scaling: how do you run session-based apps on Kubernetes?**
    Spring Session with Redis/JDBC (no sticky sessions), secure cookie settings, session timeout policies, and concurrent session control backed by the shared store.

29. **How do you secure Spring Boot Actuator?**
    Expose only needed endpoints, separate management port/network, require a dedicated role, never expose `env`, `heapdump`, `configprops` publicly; use `EndpointRequest.toAnyEndpoint()` matchers.

30. **How would you migrate a large Spring Security 5 codebase to 6/7?**
    Upgrade to 5.8 first and fix deprecations (it has the 6.0 opt-in flags), migrate to lambda DSL, `requestMatchers`, `authorizeHttpRequests`, `@EnableMethodSecurity`, explicit context saving, `jakarta.*`; run the OpenRewrite Spring Boot/Security recipes; rely on security regression tests.

31. **How do you protect against credential stuffing and brute force?**
    MFA, rate limiting at gateway, progressive delays/lockout (`AuthenticationFailureBadCredentialsEvent` listener), breached-password checks, bot detection/CAPTCHA, monitoring.

32. **What would you log for security auditing, and what never?**
    Log: authentication success/failure, authorization denials, privilege changes, token issuance, with user/tenant/correlation IDs. Never: passwords, tokens, secrets, full PII.

33. **HS256 vs RS256 for JWTs in a microservice estate?**
    HS256 uses a shared secret: every verifier can also forge tokens. RS256/ES256: only the IdP holds the private key; services verify with public keys from JWKS, which also enables key rotation via `kid`.

34. **A user's role is revoked but they still have access. Why, and how to fix?**
    Roles are baked into a still-valid JWT (or cached session). Fix with short token TTL, refresh-time re-evaluation, session invalidation on role change (Spring Session lookup by principal), or runtime permission lookup for sensitive operations.

35. **How does Spring Security mitigate OWASP Top 10 risks?**
    Broken access control (URL + method security, deny by default), crypto failures (password encoders, TLS/HSTS), injection (not directly; use parameterized queries), security misconfiguration (secure defaults, headers), identification & authentication failures (session fixation protection, MFA, OIDC), SSRF and logging are outside its scope but addressed by architecture.

### Scenario / troubleshooting

36. **POST requests return 403 but GET works.** Missing CSRF token (cookie-based app) or CORS preflight blocked.
37. **Login succeeds but the next request is anonymous.** Context not saved (custom auth filter in 6.x without `SecurityContextRepository.saveContext`), session not created due to `STATELESS`, or cookie not sent (`SameSite`/domain/HTTPS issues).
38. **`@PreAuthorize` ignored.** Missing `@EnableMethodSecurity`, self-invocation, or class not a Spring bean.
39. **JWT always 401.** Wrong `issuer-uri`, audience mismatch, clock skew, IdP keys unreachable, or wrong signing algorithm. Check the `WWW-Authenticate` header and TRACE logs.
40. **Everything returns 401 including error pages.** `/error` is not permitted, so the error dispatch itself is secured.
