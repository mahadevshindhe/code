# Spring Security

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Spring Security is a chain of **servlet filters** in front of your controllers, plus **interceptors** around your methods.

```mermaid
flowchart LR
    REQ["Request"] --> FCP["FilterChainProxy<br/>first matching chain wins"]
    FCP --> H["Security headers"] --> CS["CSRF"] --> AU["Authentication<br/>JWT, session, form"] --> EX["Exception translation<br/>401 or 403"] --> AZ["Authorization<br/>URL rules"] --> C["Controller"]
    C --> M["Method security<br/>@PreAuthorize"] --> S["Service"]
```

| Term | Meaning |
|---|---|
| `SecurityFilterChain` | A set of rules for some of the requests |
| `Authentication` | Who is calling, with authorities |
| `SecurityContextHolder` | Where the current `Authentication` lives (a `ThreadLocal`) |
| `GrantedAuthority` | A permission string: `ROLE_ADMIN`, `SCOPE_orders:read` |
| `AuthenticationManager` | Checks credentials |
| `AuthorizationManager` | Decides whether access is allowed |

## 2. Why It Matters for an Architect

- **Configuration order changes the meaning.** The first matching rule wins, and one line in the wrong place opens an API.
- **Good defaults exist.** With the starter on the class path, everything needs a login. Most holes come from switching things off.
- **Two layers are better than one.** URL rules can miss a path; method rules still hold.
- **It should be the same everywhere.** Deliver it as a shared starter with tests, not by copy and paste.

## 3. Scenario: A Deny-by-Default API

Two chains: a stateless one for the API and a session-based one for browser pages.

```java
@Configuration
@EnableMethodSecurity
class SecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/api/orders/**").hasAuthority("SCOPE_orders:read")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter())))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(c -> c.disable())                  // bearer tokens only, no cookies: see section 7
                .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain web(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/public/**").permitAll()
                        .anyRequest().authenticated())
                .formLogin(Customizer.withDefaults())
                .build();
    }
}
```

`anyRequest().denyAll()` pays off when someone adds `/api/forgotten` without a rule. Tested with a valid token:

| Request | Result |
|---|---|
| `GET /api/orders/1` with the scope | 200 |
| Same without a token | 401 |
| Same without the scope | 403 |
| `GET /api/admin/ping` without the role | 403 |
| `GET /api/forgotten`, a controller nobody wrote a rule for | **403** |

With `anyRequest().authenticated()`, the last one would be open to every user who can log in.

## 4. Scenario: Which Chain Handles This Request?

```mermaid
flowchart TB
    R["GET /api/orders/1"] --> C1{"Chain 1<br/>/api/** ?"}
    C1 -->|"yes: use only this chain"| X1["stateless rules"]
    C1 -->|no| C2{"Chain 2<br/>any request"}
    C2 --> X2["session rules"]
```

- Only **one** chain runs. Give specific chains a lower `@Order`, and put the catch-all last.
- Inside a chain, order rules **from specific to general**.
- Let the last chain match everything. A path that matches no chain gets no protection.
- For debugging, set `logging.level.org.springframework.security: TRACE` outside production. It shows each filter and decision.

## 5. Scenario: Roles That Never Arrive

The token contains `"roles": ["ADMIN"]`, but `hasRole("ADMIN")` always gives 403. By default Spring reads only `scope` or `scp`. Map the other claim, and keep the scopes:

```java
static JwtAuthenticationConverter converter() {
    var scopes = new JwtGrantedAuthoritiesConverter();
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(jwt -> {
        List<String> roles = Optional.ofNullable(jwt.getClaimAsStringList("roles")).orElse(List.of());
        return Stream.concat(
                scopes.convert(jwt).stream(),
                roles.stream().<GrantedAuthority>map(r -> new SimpleGrantedAuthority("ROLE_" + r))).toList();
    });
    return converter;
}
```

`hasRole("ADMIN")` checks for `ROLE_ADMIN`. `hasAuthority("ADMIN")` checks the exact text. Keycloak nests its roles in `realm_access.roles`, so the lookup differs there.

**Scope and role answer different questions.** A scope says what the *app* was allowed to do. A role says what the *user* may do. Sensitive operations need both.

## 6. Scenario: The Annotation That Did Nothing

```java
@Service
class Refunds {
    @PreAuthorize("hasRole('SUPPORT')")
    public String refund() { ... }

    public String processAll() { return refund(); }     // not checked!
}
```

```mermaid
flowchart LR
    A["Controller"] -->|"refund()"| P["Proxy<br/>checks the role"] --> T["Refunds.refund()"]
    B["Controller"] -->|"processAll()"| P2["Proxy<br/>nothing to check"] --> T2["Refunds.processAll()"]
    T2 -->|"this.refund(): bypasses the proxy"| T3["Refunds.refund()"]
```

In a test with a user who lacked the role, `refund()` was denied and `processAll()` **succeeded**. Method security works through a proxy, exactly like `@Transactional`, and a call within the same object skips it.

| Cause | Fix |
|---|---|
| Self-invocation | Annotate the entry method, or move the method to another bean |
| `@EnableMethodSecurity` missing | Add it: without it, annotations are silently ignored |
| Object created with `new` | Only Spring beans are protected |

For object rules, prefer ownership in the query, as shown in [Authentication and Authorization](../authentication-and-authorization#6-scenario-the-order-that-belongs-to-someone-else). `@PostAuthorize` is an alternative for reads, but it runs *after* the method, so never use it on something that changes data.

## 7. Scenario: May We Disable CSRF?

In a **cross-site request forgery**, another site makes the user's browser send a request, and the browser attaches the cookie automatically.

```mermaid
sequenceDiagram
    participant U as Browser, logged in at bank.example
    participant E as evil.example
    participant B as bank.example
    U->>E: visits page
    E-->>U: hidden form that posts to the bank
    U->>B: POST /transfer + session cookie
    Note over B: without a CSRF token this<br/>looks like a real request
```

| Credential | Browser sends it automatically? | CSRF protection |
|---|---|---|
| Session cookie, including a BFF | **Yes** | **Keep it** |
| JWT in a cookie | **Yes** | **Keep it** |
| HTTP Basic in a browser | **Yes** | **Keep it** |
| `Authorization: Bearer` set by code | No | May be disabled |

"We use JWT" is therefore not the criterion. **How the credential travels** is. `SameSite` cookies help, but treat them as an additional layer. **CORS is not CSRF protection:** it controls who may *read* responses, and simple form posts are sent regardless.

## 8. Scenario: Losing the Identity

The security context is a `ThreadLocal`, so work on another thread does not see it.

| Situation | Solution |
|---|---|
| `@Async`, executors | `DelegatingSecurityContextExecutor`, or `DelegatingSecurityContextAsyncTaskExecutor` |
| Message listeners | No user is present. Carry the user ID as *data*, and authorize the service itself |
| WebFlux | `ReactiveSecurityContextHolder` and Reactor's context |
| Scheduled jobs | Run with a dedicated service identity |

Often the best solution is to pass the user ID as a normal method argument. See also [Concurrency and Virtual Threads](../../10-java-platform-at-scale/concurrency-and-virtual-threads).

## 9. What You Get by Default

Headers on a simple response in the test application:

| Header | Value | Prevents |
|---|---|---|
| `Cache-Control` | `no-cache, no-store, max-age=0, must-revalidate` | Private data in caches |
| `X-Content-Type-Options` | `nosniff` | Content-type guessing |
| `X-Frame-Options` | `DENY` | Clickjacking |
| `X-XSS-Protection` | `0` | Turns off an unsafe legacy browser filter |

`Strict-Transport-Security` is added on HTTPS responses only. **Content-Security-Policy is not set**, because it depends on your pages: add it yourself for anything that serves HTML.

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| URL rules vs method rules | Visible in one place; path mistakes | Close to the logic; easy to forget. **Use both** |
| `denyAll` vs `authenticated` as last rule | New endpoints fail safely | Less work; new endpoints are open to all users |
| Stateless vs session | Scales without a store | Simple logout |
| Annotations with SpEL vs custom beans | Short | Type-safe and testable for complex rules |
| Shared starter vs local configuration | Consistent, one place to fix | Freedom; drift |

## 11. Anti-patterns

- **`permitAll()` "for now".**
- **`csrf.disable()` copied from a tutorial** into a cookie-based application.
- **`web.ignoring()` for API paths.** It skips all filters, headers included. Use `permitAll()`.
- **CORS with `*` or a reflected origin** together with credentials.
- **Own filters for JWT parsing.** The resource server support is tested; your filter usually forgets the audience.
- **`NoOpPasswordEncoder`** outside of tests.
- **Turning security off in tests**, so that no rule is ever tested.
- **Depending on `spring.security.user.password`** in production.

## 12. Testing

```java
@Test
void otherCustomersOrderLooksMissing() throws Exception {
    mvc.perform(get("/api/orders/2")
                    .with(jwt().jwt(j -> j.subject("alice"))
                               .authorities(new SimpleGrantedAuthority("SCOPE_orders:read"))))
       .andExpect(status().isNotFound());
}
```

`jwt()` comes from `spring-security-test` and skips token validation. Keep at least one test with a **real signed token**, otherwise a missing audience check goes unnoticed.

For every endpoint, test four cases: no credential, missing permission, someone else's object, and success.

## 13. Design Checklist

- [ ] The last rule of each API chain is `denyAll()`
- [ ] `@EnableMethodSecurity` is active and sensitive services are annotated
- [ ] No protected method is called through `this`
- [ ] Role and scope mapping is tested with a real token
- [ ] CSRF is disabled only where no cookie authenticates the user
- [ ] CORS lists exact origins
- [ ] A Content-Security-Policy exists for HTML
- [ ] Actuator has its own rules
- [ ] Error responses contain no stack traces or internals
- [ ] The four security cases are tested per endpoint
- [ ] Common configuration lives in a shared, versioned starter

---

## 14. Interview Questions

1. **How does a request pass through Spring Security?**
   `FilterChainProxy` selects the first matching chain. Its filters authenticate, translate errors and authorize, and then the controller runs.

2. **Why can `@PreAuthorize` have no effect?**
   Self-invocation bypasses the proxy, method security is not enabled, or the object is not a Spring bean.

3. **When is it safe to disable CSRF?**
   When the browser never attaches the credential by itself, for example with bearer tokens in a header.

4. **`hasRole` vs `hasAuthority`?**
   `hasRole("X")` looks for `ROLE_X`; `hasAuthority` compares the exact string.

5. **Why more than one `SecurityFilterChain`?**
   APIs and browser pages need different login, session and CSRF rules. Only the first matching chain applies.

6. **CORS vs CSRF?**
   CORS relaxes the browser's rule about reading responses across origins. CSRF protection stops unwanted state changes that use the victim's cookies.

7. **How do you enforce rules across 40 services?**
   A shared starter with safe defaults, contract tests in the pipeline, and checks at the gateway as an extra layer.

8. **What happens to the user's identity in `@Async`?**
   It is lost unless the executor copies the context. Passing the user ID explicitly is often clearer.

---

## 15. References

- Spring Security reference: *Architecture*, *Authorize HTTP Requests*, *Method Security*, *CSRF*, *Testing* (docs.spring.io)
- Laurențiu Spilcă, *Spring Security in Action* (2nd ed., 2024)
- OWASP Cheat Sheets: *Cross-Site Request Forgery Prevention*, *Content Security Policy*, *REST Security*
- MDN Web Docs, *Cross-Origin Resource Sharing (CORS)*
