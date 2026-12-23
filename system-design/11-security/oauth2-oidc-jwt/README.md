# OAuth2 / OIDC / JWT

> Status: DONE. Notes only, no runnable code.

## 1. Concept

Three things that are often mixed up:

| | What it is | Answers |
|---|---|---|
| **OAuth 2.0** | A framework for **delegated authorization** | May this app call this API for this user? |
| **OpenID Connect (OIDC)** | An **identity** layer on top of OAuth 2.0 | Who logged in, when and how? |
| **JWT** | A signed **token format** | Can I trust these claims without calling anyone? |

| Role | Example |
|---|---|
| Resource owner | The user |
| Client | Web app, mobile app, batch job |
| Authorization server (identity provider) | Keycloak, Entra ID, Okta, Auth0 |
| Resource server | Your API |

| Token | For whom | Use |
|---|---|---|
| **ID token** | The client | Who logged in. **Never send it to an API** |
| **Access token** | The API | Permission to call. The client treats it as opaque |
| **Refresh token** | The authorization server | Obtain new access tokens |

## 2. Why It Matters for an Architect

- **You choose the flow**, and the wrong one exposes tokens.
- **Token lifetime is a security decision with a performance price.** It is the time a stolen token or a dismissed employee keeps working.
- **Every API must validate completely.** A valid signature is not enough.
- **The identity provider becomes a critical dependency** for each login, so its availability belongs in your design.

## 3. The Main Flow: Authorization Code with PKCE

```mermaid
sequenceDiagram
    participant B as Browser
    participant C as Client app
    participant A as Authorization server
    participant R as API
    B->>C: click login
    C->>C: create code_verifier, state, nonce
    C-->>B: redirect with hash of the verifier
    B->>A: login + MFA + consent
    A-->>B: redirect with short-lived code
    B->>C: code + state
    C->>A: code + code_verifier (back channel)
    A->>A: hash(verifier) matches?
    A-->>C: access, ID and refresh token
    C->>R: Authorization: Bearer access token
    R->>R: validate locally
    R-->>C: data
```

| Protection | Stops |
|---|---|
| **PKCE** (`code_verifier`) | Someone who steals the code from redeeming it |
| **state** | An attacker injecting *their* login into your session (CSRF) |
| **nonce** | Replay of an old ID token |
| **Exact redirect URI matching** | Codes being sent to an attacker's site |

### Which flow?

```mermaid
flowchart TB
    Q1{"Is a user involved?"} -->|no| CC["Client credentials"]
    Q1 -->|yes| Q2{"Does the device have<br/>a browser and keyboard?"}
    Q2 -->|no| DC["Device authorization<br/>TV, CLI"]
    Q2 -->|yes| AC["Authorization code + PKCE<br/>web, mobile, SPA"]
    AC --> Q3{"Calling another API<br/>for the same user?"}
    Q3 -->|yes| TE["Token exchange"]
```

RFC 9700 (January 2025), the current security practice for OAuth, says the **password grant must not be used** and the **implicit grant should not**. If you find them in a system, plan their replacement.

## 4. Scenario: Validating a JWT Properly

A JWT has three Base64url parts: `header.payload.signature`. It is **signed, not encrypted**: anyone holding it can read it.

```json
{
  "iss": "https://id.example.com",
  "sub": "alice",
  "aud": "orders-api",
  "scope": "orders:read",
  "iat": 1790000000,
  "exp": 1790000300
}
```

```mermaid
flowchart LR
    T["Token"] --> S{"Signature valid,<br/>expected algorithm?"} --> I{"iss is my<br/>provider?"} --> A{"aud is me?"} --> E{"Not expired?"} --> P{"Scope and<br/>object rule?"} --> OK["Allow"]
```

A Spring resource server was tested with manipulated tokens:

| Token | Result |
|---|---|
| Valid | 200 |
| Signed with another key | 401, invalid signature |
| `alg: none` | 401, unsupported algorithm |
| HS256, using the public key as the secret | 401, other algorithm expected |
| Wrong `iss` | 401 |
| `aud` is another API | 401, **only because `audiences` was configured** |
| Expired 90 s ago | 401 |
| Expired 30 s ago | **200**: Spring allows 60 s of clock skew |
| Scope missing | 403 |

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: https://id.example.com
          audiences: orders-api          # not checked unless you set it
```

> **Why the audience matters.** Without it, a token issued for the harmless newsletter API also opens the payments API, because both trust the same provider. Whoever runs or breaks into the newsletter service can then replay its users' tokens.

## 5. Scenario: Keys and Rotation

APIs download public keys from the provider's **JWKS** endpoint and choose one by the `kid` in the token header.

```mermaid
sequenceDiagram
    participant I as Identity provider
    participant A as API
    Note over I: publish new key 2 beside key 1
    I->>I: later: sign with key 2
    A->>A: unknown kid = 2
    A->>I: fetch JWKS once
    I-->>A: keys 1 and 2
    Note over I: remove key 1 after all<br/>old tokens have expired
```

- Validation is local, so an outage of the provider does not stop requests with valid tokens, as long as the keys are cached.
- Prefer **asymmetric** algorithms (RS256, ES256). With HS256, every service that can verify a token can also *create* one.

## 6. Scenario: Browser Apps and the BFF

| Where the SPA keeps tokens | If malicious script runs (XSS) |
|---|---|
| `localStorage` | Token is stolen and used from anywhere |
| JavaScript memory | Harder to steal, but still possible; lost on reload |
| **Not in the browser: BFF session** | No token to steal; attacker can only act while the page is open |

```mermaid
flowchart LR
    B["Browser<br/>HttpOnly session cookie"] --> F["BFF<br/>holds the tokens"]
    F -->|"access token"| O["Orders API"]
    F -->|"access token"| P["Profile API"]
    F <-->|"code flow, refresh"| I["Identity provider"]
```

For applications with sensitive data, use a **Backend for Frontend**. The price is a stateful component and CSRF protection. See [API Gateway and BFF](../../09-microservices-patterns/api-gateway-and-bff#5-scenario-bff-and-browser-security).

```java
@Bean
SecurityFilterChain bff(HttpSecurity http) throws Exception {
    return http
            .authorizeHttpRequests(a -> a.anyRequest().authenticated())
            .oauth2Login(Customizer.withDefaults())      // code flow; tokens stay on the server
            .csrf(c -> c.spa())                          // cookie-to-header token for JavaScript clients
            .build();
}
```

## 7. Scenario: Revoking Something That Cannot Be Revoked

An employee is dismissed at 10:00. The access token is valid until 11:00, and APIs check it locally without asking anyone.

| Approach | Works after | Cost |
|---|---|---|
| **Short access tokens** (5 to 15 min) + revoke refresh token | Remaining lifetime | More refresh calls |
| **Opaque tokens + introspection** | At once (or cache time) | A call to the provider per request |
| **Deny list** of token IDs | Propagation time | Shared state; keep entries only until expiry |
| **Shared signals** between provider and services | Seconds | Support still limited |

**Usual answer:** short access tokens for everything, plus an online check for the few dangerous operations.

**Refresh token rotation** makes theft visible: each use returns a new token and invalidates the old one. If an old one appears again, either the thief or the user holds a copy, so the whole family is revoked.

```mermaid
flowchart LR
    R1["RT1"] -->|used| R2["RT2"] -->|used| R3["RT3"]
    R1 -.->|"used again: theft"| X["Revoke the family,<br/>force login"]
```

**Sender-constrained tokens** (mTLS-bound, or DPoP) go further. They work only together with the client's private key, so a stolen token alone is useless.

## 8. Scenario: Identity Across Services

Orders calls Payments because Alice clicked "buy". Which token does Payments receive?

| Option | Payments sees | Comment |
|---|---|---|
| Forward Alice's token | Alice | Simple; the audience must cover both APIs, so the token is too powerful |
| Client credentials | Orders service | User is lost; Payments must trust Orders completely |
| **Token exchange** (RFC 8693) | Alice, *through* Orders | Narrow audience and scope; one more call, cacheable |

Forwarding is acceptable inside one small trust domain. At larger boundaries, exchange the token. For background work with no user, use client credentials.

## 9. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| JWT vs opaque token | Local, quick validation; slow revocation | Immediate revocation; depends on the provider |
| Short vs long lifetime | Small damage window; more load on provider | Less traffic; long exposure |
| SPA with tokens vs BFF | No extra backend | Tokens stay out of reach of scripts |
| Many claims vs few | Fewer lookups; large headers, stale data, leaks | Small and current; lookups needed |
| Hosted vs self-run provider | No operations; cost, data location | Control; you own upgrades and uptime |

## 10. Anti-patterns

- **Using OAuth 2.0 alone as login.** An access token says nothing about who is present. Use OIDC.
- **Sending the ID token to APIs.**
- **Not checking `aud`.**
- **Decoding a JWT without verifying it**, "because the gateway did".
- **Personal data or secrets in a JWT.** It is readable and ends up in logs.
- **Tokens in URLs.** They land in browser history, logs and `Referer` headers.
- **Wildcard redirect URIs.**
- **Access tokens that live 24 hours.**
- **Client secrets in mobile or browser apps.** Everyone can extract them; use PKCE.
- **Writing your own authorization server.**

## 11. Java / Spring Toolkit

| Need | Tool (Boot 4 names) |
|---|---|
| Protect an API | `spring-boot-starter-security-oauth2-resource-server` |
| Login, BFF, calling APIs | `spring-boot-starter-security-oauth2-client` |
| Own provider, if unavoidable | Spring Authorization Server, or Keycloak |
| Opaque tokens | `spring.security.oauth2.resourceserver.opaquetoken.*` |
| Roles from another claim | `JwtAuthenticationConverter`, or `...jwt.authorities-claim-name` and `...authority-prefix` |

Spring turns `scope: "orders:read"` into the authority `SCOPE_orders:read`. Roles in other claims are **ignored** until you map them. The converter is shown in [Spring Security](../spring-security).

> **Code:** [`UrlSigner`](../../04-caching/cdn/src/main/java/com/sysdesign/cdn/UrlSigner.java) uses the same idea as a JWT in about 60 lines: signed data with an expiry, verified without a lookup and compared in constant time.

## 12. Design Checklist

- [ ] Authorization code with PKCE for all user logins
- [ ] No implicit or password grant anywhere
- [ ] Redirect URIs match exactly
- [ ] APIs validate signature, algorithm, `iss`, `aud` and `exp`
- [ ] Access tokens live for minutes; refresh tokens rotate
- [ ] Browser apps with sensitive data use a BFF
- [ ] Scopes are narrow and named after business actions
- [ ] A plan exists for revoking a user within a known time
- [ ] Key rotation has been tested
- [ ] Behaviour is known for when the identity provider is down
- [ ] Tokens never appear in logs or URLs

---

## 13. Interview Questions

1. **OAuth 2.0 vs OIDC?**
   OAuth delegates access to an API. OIDC adds the ID token and standard claims, so the client knows who logged in.

2. **What does PKCE protect against?**
   Theft of the authorization code. Only the client that started the flow knows the verifier.

3. **Which claims must an API check?**
   Signature with an expected algorithm, then issuer, audience and expiry, followed by scope and object-level rules.

4. **How do you revoke a JWT?**
   You cannot directly. Use short lifetimes, revoke the refresh token, and add an online check or deny list for critical operations.

5. **JWT or opaque token?**
   JWT for scale and independence from the provider. Opaque when immediate revocation or hidden content matters.

6. **Where should a SPA store tokens?**
   Preferably nowhere. A BFF keeps them on the server and gives the browser an HttpOnly cookie.

7. **RS256 or HS256?**
   RS256 or ES256 when more than one party verifies. A shared HS256 secret lets every verifier create tokens.

8. **What happens when the identity provider is down?**
   New logins and refreshes fail. Existing tokens work until expiry if keys are cached. A longer lifetime improves that and worsens revocation.

---

## 14. References

- RFC 6749 (OAuth 2.0), RFC 7636 (PKCE), RFC 7519 (JWT), RFC 8693 (Token Exchange), RFC 9449 (DPoP)
- RFC 9700, *Best Current Practice for OAuth 2.0 Security* (January 2025)
- RFC 8725, *JSON Web Token Best Current Practices*
- OpenID Connect Core 1.0 (openid.net)
- Spring Security reference, *OAuth2* (docs.spring.io)
- Justin Richer and Antonio Sanso, *OAuth 2 in Action*
