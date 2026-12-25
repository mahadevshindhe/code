# OpenID Connect and JWT

## 1. What is the concept?

**OpenID Connect** adds an identity layer to OAuth2: an ID token describing the authentication event, discovery metadata and a UserInfo endpoint. **JWT** is a signed token format. OIDC uses JWT for ID tokens; access tokens may be JWTs or opaque.

## 2. Why is it required?

The gateway must decide in microseconds whether a request is authentic. A signed token can be verified locally without calling the identity provider on every request.

## 3. Business problem it solves

It provides single sign-on across channels and removes the identity provider as a per-request bottleneck and availability dependency.

## 4. Architecture and design

| Token | Audience | Purpose | Send to APIs? |
|---|---|---|---|
| ID token | The client | Proves authentication | No |
| Access token | The API | Authorises calls | Yes |
| Refresh token | Authorisation server | Obtains new tokens | Never |

| Validation | Latency | Revocation |
|---|---|---|
| Local JWT signature | Very low | At expiry |
| Introspection | A network call, cacheable | Near immediate |

## 5. How it works internally

Validation steps, all mandatory:

1. Parse the header; accept only allow-listed algorithms.
2. Find the key by `kid` in the cached JWKS; on an unknown `kid`, refresh once with rate limiting.
3. Verify the signature.
4. Check `iss` exactly, `aud` contains this API, `exp` and `nbf` with small clock skew.
5. Map claims to authorities.

Spring Security performs signature, issuer and timestamp checks from `issuer-uri`. Audience validation needs `spring.security.oauth2.resourceserver.jwt.audiences`.

## 6. Real-world enterprise example

A wealth platform accepted any token from its realm because audience was never checked. A token issued to a marketing app could read portfolios. Adding audience validation at the gateway and services closed the hole.

## 7. Architecture diagram

```mermaid
flowchart TD
  T["Bearer token"] --> A{"Algorithm allowed?"}
  A -->|no| X["401"]
  A -->|yes| K{"Key for kid in JWKS cache?"}
  K -->|no| F["Refresh JWKS once"] --> S
  K -->|yes| S{"Signature valid?"}
  S -->|no| X
  S -->|yes| C{"iss, aud, exp, nbf valid?"}
  C -->|no| X
  C -->|yes| R{"Required role or scope?"}
  R -->|no| Y["403"]
  R -->|yes| O["Forward"]
```

## 8. Advantages and disadvantages

**Advantages**

- Local, fast and scalable validation
- Standard discovery simplifies configuration

**Disadvantages**

- No immediate revocation
- Claims are readable by anyone holding the token

## 9. Design considerations

- Keep tokens small. Large role lists can exceed proxy header limits, which commonly sit around 8 KB.
- Prefer asymmetric algorithms such as RS256 or ES256, so APIs hold only public keys.
- Practise key rotation: publish the new key, wait for caches, then sign with it.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Sending the ID token to APIs | Wrong audience; send the access token |
| Decoding without verifying | Anyone can forge claims |
| Personal data in claims | JWTs are encoded, not encrypted, and end up in logs |

## 11. When to use and when not to use

**Good fit**

- JWT access tokens for high-volume APIs with short lifetimes
- Opaque tokens for external clients when claims must stay private

**Poor fit or caution**

- JWT as a server session replacement when immediate logout is required

## 12. Related practical labs

- [Lab 02 – Keycloak and JWT Security](../../labs/02-keycloak-jwt-security/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **A token is valid but the user was disabled a minute ago. What happens?**<br/>It works until expiry; reduce lifetime or introspect for sensitive operations.
2. **What does `kid` solve?**<br/>Key selection, which enables rotation without downtime.
3. **401 or 403?**<br/>401 when identity is missing or invalid, 403 when a valid identity lacks permission.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
