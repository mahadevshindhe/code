# Selection Matrix

A method for a traceable decision. The scores below are an **example with subjective ratings**, not a general verdict.

## Procedure

```mermaid
flowchart LR
  A["1 Collect<br/>must-haves"] --> B["2 Exclude products"] --> C["3 Weight criteria"] --> D["4 Score with evidence"] --> E["5 Prove with a prototype"] --> F["6 Record as ADR"]
```

1. Knock-out criteria first: license, OSS availability of required features, target platform.
2. Set weights **before** scoring, together with operations and security.
3. Every score of 4 or 5 needs evidence: documentation or a prototype.
4. If two products differ by less than 10%, operating experience in the team decides.

## Knock-out questions

| Question | Consequence |
|---|---|
| Must OIDC work at the edge without a commercial license? | Kong OSS and Traefik Proxy need workarounds |
| Is an additional distributed store ruled out? | APISIX only in standalone mode |
| Must custom logic be written in Java? | Spring Cloud Gateway; APISIX with plugin runner |
| Do we need officially maintained OSS images for current versions? | Check Kong critically |
| Do more than a few external consumers need their own credentials? | Kong or APISIX |

## Example: Java-based payment provider with 5 teams

Scale 1 (weak) to 5 (strong), weights in percent.

| Criterion | Weight | Spring Cloud Gateway | Kong OSS | APISIX | Traefik |
|---|---|---|---|---|---|
| Fit with team skills | 25 | 5 | 2 | 2 | 3 |
| Security features in OSS | 20 | 5 | 3 | 5 | 2 |
| Custom edge logic | 15 | 5 | 3 | 3 | 2 |
| Consumer management | 10 | 1 | 5 | 5 | 1 |
| Dynamic configuration | 10 | 2 | 4 | 5 | 5 |
| Operating effort | 10 | 4 | 4 | 2 | 5 |
| Observability | 10 | 5 | 4 | 5 | 4 |
| **Weighted total** | **100** | **4.20** | **3.25** | **3.65** | **2.95** |

## Sensitivity

If the company is not a Java shop and 200 partners are planned (skills 10%, consumer management 25%), the result changes:

| | Spring Cloud Gateway | Kong OSS | APISIX | Traefik |
|---|---|---|---|---|
| **Weighted total** | **3.60** | **3.70** | **4.10** | **2.65** |

A ranking that reverses with plausible weights is not a clear result. Then a prototype with the two best candidates decides.

## Typical starting points

| Situation | First candidate |
|---|---|
| Java team, specific edge logic | Spring Cloud Gateway |
| Many partners, frequent rule changes, OSS only | APISIX |
| Kong knowledge or Enterprise contract present | Kong |
| Container platform, internal services | Traefik |
| Small team in a public cloud | Managed gateway of the provider |

**Next**: record the decision using [ADR-001](../docs/architecture-decisions/adr-001-gateway-selection.md) as a template.
