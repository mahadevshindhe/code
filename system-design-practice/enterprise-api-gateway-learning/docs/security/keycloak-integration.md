# Keycloak Integration

## 1. What is the concept?

Keycloak is an open-source identity provider (Apache-2.0) supporting OAuth2, OIDC and SAML, with user federation to LDAP or Active Directory and brokering to other providers.

## 2. Why is it required?

Building login, MFA, password reset and federation in-house is slow and risky. Keycloak provides them behind standard protocols, so services depend on OIDC and not on the product.

## 3. Business problem it solves

One login across channels, central MFA policy, and a single place to disable leavers.

## 4. Architecture and design

| Concept | Meaning | Guidance |
|---|---|---|
| Realm | Isolated tenant of users and clients | One per user population, not per application |
| Client | An application or API | Separate clients for frontend, partner and API audience |
| Realm role | Role across the realm | Broad roles: `customer`, `admin` |
| Client role | Role within one client | Application-specific permissions |
| Client scope | Reusable claim mappings | Add audience mappers here |

## 5. How it works internally

Keycloak puts realm roles under `realm_access.roles`. Spring Security reads `scope`/`scp` by default, so roles are ignored until a converter maps them to `ROLE_` authorities. This is the most common integration failure.

**Issuer mismatch** is the second. Browsers reach Keycloak at `http://localhost:8180`; containers reach it at `http://keycloak:8080`. The `iss` claim must equal the configured issuer. Lab 02 sets a fixed public hostname on Keycloak, keeps that value as `issuer-uri`, and fetches keys over the internal address with `jwk-set-uri`.

## 6. Real-world enterprise example

A retailer federates staff from Active Directory and customers from Keycloak's own store in two realms. The gateway trusts both issuers but maps them to different route groups, so a staff token cannot be used on customer endpoints.

## 7. Architecture diagram

```mermaid
flowchart LR
  B["Browser or curl"] -->|"localhost:8180"| K["Keycloak<br/>realm: gateway-lab"]
  B -->|"Bearer token"| G["Gateway :8080"]
  G -->|"JWKS over internal network"| K
  G -->|"token relayed"| C["Customer service<br/>validates again"]
  K --> DB[("PostgreSQL")]
  AD["LDAP / AD"] -.->|"federation"| K
```

## 8. Advantages and disadvantages

**Advantages**

- Standards-based, mature and extensible
- Realm export makes labs reproducible

**Disadvantages**

- You operate a security-critical service with regular upgrades
- Custom extensions tie you to internal APIs

## 9. Design considerations

- Production uses `start` with an external database, TLS and at least two nodes; `start-dev` is for labs only.
- Keep realm configuration in version control without secrets.
- Do not publish the admin console on the public hostname.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Realm per application | Breaks single sign-on and multiplies administration |
| Setting `issuer-uri` to the container name | Tokens issued through localhost fail validation |
| Committing exported client secrets | Scrub exports; inject secrets at deployment |

## 11. When to use and when not to use

**Good fit**

- Self-hosted identity with federation needs
- Data-residency constraints that rule out SaaS

**Poor fit or caution**

- A small team without operating capacity, where a managed provider is safer

## 12. Related practical labs

- [Lab 02 – Keycloak and JWT Security](../../labs/02-keycloak-jwt-security/README.md)
- [Lab 13 – Enterprise API Platform](../../labs/13-enterprise-api-platform/README.md)

## 13. Interview questions

1. **Token is valid but every role check returns 403. Why?**<br/>Realm roles are not mapped; add a converter for `realm_access.roles`.
2. **What happens on Keycloak failure?**<br/>Cached keys keep validating existing tokens; logins and refreshes fail.
3. **How do you model multi-tenancy?**<br/>Realms for hard isolation with few tenants; organisations or claims for many tenants.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
