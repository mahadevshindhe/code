# Module 11 – Security

How to decide who may do what (authentication and authorization), how services pass identity around (OAuth2, OIDC, JWT), how to enforce it in Java (Spring Security), where credentials live (secrets management), what attackers actually exploit (OWASP Top 10), and how to design a network where position gives no privileges (zero trust).

This module is **notes only**: each topic has a `README.md` with the concept, Mermaid diagrams, worked scenarios, trade-offs, anti-patterns, short Java / Spring snippets, a design checklist and interview questions. There is no Maven build here, but the topics link to runnable code in earlier modules. GitHub, GitLab and IntelliJ render the Mermaid diagrams directly.

| # | Topic | What you'll be able to do |
|---|---|---|
| 1 | [Authentication and Authorization](authentication-and-authorization) | Choose login factors, sessions or tokens, and a permission model |
| 2 | [OAuth2 / OIDC / JWT](oauth2-oidc-jwt) | Pick the right flow, validate tokens fully, plan revocation |
| 3 | [Spring Security](spring-security) | Read the filter chain, build a deny-by-default API, test it |
| 4 | [Secrets Management](secrets-management) | Store, deliver, rotate and revoke secrets; encrypt with a KMS |
| 5 | [OWASP Top 10](owasp-top-10) | Map each risk to a design decision and a Java control |
| 6 | [Zero Trust](zero-trust) | Authenticate every call, limit lateral movement, migrate in steps |

**Suggested order:** 1 → 2 → 3 → 5 → 4 → 6.

## How the topics fit together

```mermaid
flowchart LR
    U["User"] -->|"MFA or passkey"| IDP["Identity provider<br/>OIDC"]
    U --> GW["Gateway or BFF<br/>coarse checks"]
    IDP -.->|"tokens"| GW
    GW -->|"access token, mTLS"| O["Orders service<br/>Spring Security"]
    O -->|"own identity, mTLS"| P["Payments service<br/>checks again"]
    O --> DB[("Database<br/>least privilege")]
    SM["Secrets manager"] -.->|"short-lived credentials"| O
    O -.-> AUD["Audit log and alerts"]
    P -.-> AUD
```

Each hop makes its **own** decision. No service trusts a request only because it came from inside.

## Which topic for which question?

| Question | Start with |
|---|---|
| Changing the ID in the URL shows another customer's order | [Object-level authorization](authentication-and-authorization#6-scenario-the-order-that-belongs-to-someone-else) |
| Where should a browser app keep its tokens? | [Browser apps and the BFF](oauth2-oidc-jwt#6-scenario-browser-apps-and-the-bff) |
| A user was fired, but the token still works | [Revoking a JWT](oauth2-oidc-jwt#7-scenario-revoking-something-that-cannot-be-revoked) |
| `@PreAuthorize` seems to be ignored | [The annotation that did nothing](spring-security#6-scenario-the-annotation-that-did-nothing) |
| Is it safe to disable CSRF protection? | [CSRF](spring-security#7-scenario-may-we-disable-csrf) |
| A password was committed to Git | [Leaked secret](secrets-management#5-scenario-a-secret-in-git) |
| Users can submit a URL that we call | [SSRF](owasp-top-10#5-scenario-ssrf-through-a-webhook) |
| "It is internal, so it does not need a login" | [Zero Trust](zero-trust) |

## Threat modelling in one table

Before choosing controls, draw the data flow, mark every **trust boundary**, and ask six questions (STRIDE) at each one:

| Threat | Question | Typical control |
|---|---|---|
| **S**poofing | Can someone pretend to be another user or service? | MFA, mTLS, token validation |
| **T**ampering | Can data be changed on the way or at rest? | TLS, signatures, authenticated encryption |
| **R**epudiation | Can someone deny an action? | Append-only audit log |
| **I**nformation disclosure | Can data leak? | Authorization, encryption, minimal responses |
| **D**enial of service | Can it be exhausted? | [Rate limiting](../09-microservices-patterns/rate-limiting), size limits, timeouts |
| **E**levation of privilege | Can someone gain rights? | Deny by default, least privilege |

Four rules hold throughout: **deny by default**, **authorize every object, not only every URL**, **prefer short-lived credentials**, and **use proven libraries, never your own cryptography or login protocol**.

## Versions used in these notes

Security behaviour described as "tested" was run on **Spring Boot 4.2.0** and Java 25 against a small local identity provider. Property names were checked against the Boot 4.2 configuration metadata. The risk list is **OWASP Top 10:2025**. Defaults change, so repeat the checks on your version.

## Related modules

- [HTTP / HTTPS / TLS](../02-networking-and-apis/http-https-tls): certificates, trust and mTLS, with runnable code
- [API Gateway and BFF](../09-microservices-patterns/api-gateway-and-bff) and [Service Mesh](../09-microservices-patterns/service-mesh): enforcement at the edge and between services
- [Spring Boot Production Readiness](../10-java-platform-at-scale/spring-boot-production-readiness): protecting Actuator
- [Observability](../12-observability): turning security events into alerts
