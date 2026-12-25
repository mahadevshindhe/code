# OAuth2 Overview

## 1. What is the concept?

OAuth 2.0 is a delegated **authorisation** framework: a client obtains an access token limited in scope and time instead of handling the user's password. It does not by itself tell the client who the user is; OpenID Connect adds that.

## 2. Why is it required?

APIs called by mobile apps, single-page apps and partners need revocable, narrow credentials. Shared passwords and permanent keys give none of that.

## 3. Business problem it solves

It enables third-party access (open banking, marketplaces) with user consent, and limits the damage of a leaked credential to a short lifetime and a narrow scope.

## 4. Architecture and design

| Role | In this repository |
|---|---|
| Resource owner | Customer |
| Client | Mobile app, merchant backend |
| Authorisation server | Keycloak |
| Resource server | Gateway **and** each service |

| Grant | Use for |
|---|---|
| Authorization Code with PKCE | Any client acting for a user |
| Client Credentials | Service or partner machine access |
| Refresh token | Renewing access without a new login |
| Token Exchange (RFC 8693) | Narrowing a token for a downstream service |

The implicit and password grants are omitted from OAuth 2.1 drafts and discouraged by current best practice (RFC 9700). Do not design new systems on them.

## 5. How it works internally

1. The client creates a random `code_verifier` and sends its hash as `code_challenge`.
2. The user authenticates at the authorisation server, never in the client.
3. The client receives a short-lived one-time code.
4. It redeems the code together with the verifier, so a stolen code alone is useless.
5. The access token goes to the API as `Authorization: Bearer`.

A bearer token works for whoever holds it. Sender-constrained tokens (mTLS or DPoP) fix that for high-risk APIs.

## 6. Real-world enterprise example

An account-aggregation partner receives `accounts:read` for one customer for 90 days. The partner never sees credentials, the bank can revoke that single grant, and the gateway rejects any call to `/payments` because the scope is missing.

## 7. Architecture diagram

```mermaid
sequenceDiagram
  participant U as User
  participant C as Client app
  participant K as Authorisation server
  participant G as Gateway
  C->>K: Authorise request + code_challenge
  U->>K: Log in and consent
  K-->>C: Authorisation code
  C->>K: Code + code_verifier
  K-->>C: Access token, refresh token
  C->>G: API call with access token
  G->>G: Validate signature, issuer, audience, expiry
  G-->>C: 200 or 401/403
```

## 8. Advantages and disadvantages

**Advantages**

- Passwords never reach clients or APIs
- Scoped, short-lived, revocable access

**Disadvantages**

- Many options, several of them unsafe
- The authorisation server becomes critical infrastructure

## 9. Design considerations

- Access-token lifetime is your revocation delay for locally validated JWTs. Five to fifteen minutes is typical.
- Validate **audience**, or a token issued for one API works at another.
- Rotate refresh tokens for public clients and detect reuse.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Using OAuth2 as login | Use OIDC and validate the ID token |
| Browser app with a client secret | It is public; use PKCE or a BFF that keeps tokens server-side |
| One super-scope for everything | Consent and least privilege become meaningless |

## 11. When to use and when not to use

**Good fit**

- User-delegated or third-party API access
- Machine-to-machine calls with central revocation

**Poor fit or caution**

- A simple internal job where mTLS already identifies the caller

## 12. Related practical labs

- [Lab 02 – Keycloak and JWT Security](../../labs/02-keycloak-jwt-security/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Why is PKCE used even with confidential clients?**<br/>It binds the code to the client instance and mitigates code injection.
2. **How do you revoke a JWT access token?**<br/>You usually cannot instantly; use short lifetimes, a deny list for emergencies, or introspection for critical APIs.
3. **Which grant for a nightly partner batch?**<br/>Client credentials, preferably authenticated with mTLS or a signed assertion.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
