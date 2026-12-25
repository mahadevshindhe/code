# API Versioning

## 1. What is the concept?

A way to introduce incompatible contract changes while existing consumers keep working.

## 2. Why is it required?

You cannot upgrade a partner's software. Either the contract stays compatible, or old and new must coexist.

## 3. Business problem it solves

It protects partner integrations and gives the business a predictable, communicable end date for old behaviour.

## 4. Architecture and design

| Strategy | Example | For | Against |
|---|---|---|---|
| URI | `/v1/orders` | Visible, easy to route and cache | Version is part of the resource identity |
| Header | `X-API-Version: 2` | Stable URIs | Invisible in browsers, needs `Vary` |
| Media type | `Accept: application/vnd.shop.v2+json` | Per representation | Tooling support is weaker |
| Query | `?version=2` | Easy | Easily dropped, cache pitfalls |

**Default recommendation**: URI major version for external APIs, additive evolution within it, and at most two live majors.

## 5. How it works internally

The gateway maps a version to a backend: separate deployments (v1 and v2 services) or one service with an adapter. An adapter in the service that translates v1 to the current model usually costs less than running two code bases.

Spring Framework 7 and Boot 4 support version-aware request mapping in the application, so the version can also be resolved in the service. Choose one place.

Announce retirement with `Deprecation` (RFC 9745) and `Sunset` (RFC 8594) response headers. The first takes a structured date such as `@1798761600`, the second an HTTP date.

## 6. Real-world enterprise example

A shipping API split `address` into structured fields. v2 launched, v1 was served by an adapter, and headers announced a 12-month sunset. Consumer-labelled metrics showed three partners remaining in month 10, and they were contacted directly.

## 7. Architecture diagram

```mermaid
flowchart LR
  A["GET /api/v1/orders"] --> G{"Gateway"}
  B["GET /api/orders<br/>X-API-Version: 2"] --> G
  G -->|"v1 + Deprecation, Sunset"| V1["Order service v1"]
  G -->|"v2"| V2["Order service v2"]
  G -->|"unknown version"| E["400 problem+json"]
```

## 8. Advantages and disadvantages

**Advantages**

- Change without breaking consumers
- Deprecation is measurable

**Disadvantages**

- Each live version multiplies testing and patching
- Versioning can excuse careless design

## 9. Design considerations

- Define breaking: removed or renamed fields, new required input, changed meaning, stricter validation.
- Decide behaviour for a missing version: documented default or 400.
- Security fixes must reach every live version.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| New version for each additive change | Consumers never keep up; evolve additively |
| Defaulting to latest | Clients break without changing anything; default to the oldest supported |
| No usage data per version | You cannot retire anything |

## 11. When to use and when not to use

**Good fit**

- Incompatible changes with consumers you do not control

**Poor fit or caution**

- Internal APIs deployed together with their clients
- Additive changes

## 12. Related practical labs

- [Lab 08 – API Versioning](../../labs/08-api-versioning/README.md)

## 13. Interview questions

1. **URI or header versioning for partners?**<br/>URI, for visibility, simple routing and supportability.
2. **Is adding an enum value breaking?**<br/>Often yes, for clients with strict deserialisation; document tolerant reading.
3. **How do you retire a version?**<br/>Measure, announce with headers, contact, brown-out, then return 410.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
