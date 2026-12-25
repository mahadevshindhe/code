# Reference Architecture: FinTech API Platform

The target architecture for [Lab 13](../../labs/13-enterprise-api-platform/README.md), extended with production aspects. "Meridian Pay" is fictional.

## Requirements

| Type | Requirement |
|---|---|
| Functional | Customers pay orders; merchants read settlements |
| Availability | 99.95% per month for payments |
| Latency | p95 under 300 ms at the gateway |
| Load | 300 payments/s at peak, 3,000 reads/s |
| Integrity | No duplicate charge, complete audit trail |
| Compatibility | v1 for 12 months after v2 |

## Architecture

```mermaid
flowchart TB
  APP["Customer app"] --> WAF["CDN / WAF"]
  MER["Merchants, mTLS"] --> MG
  WAF --> CG["Customer gateway<br/>zones A and B"]
  MG["Merchant gateway<br/>zones A and B"]
  subgraph Zone["Service zone"]
    ORD["Order service"]
    PAY["Payment service"]
    SET["Settlement service"]
    REC["Reconciliation job"]
  end
  CG --> ORD & PAY
  MG --> SET
  ORD --> PAY
  PAY --> PDB[("Payment DB")]
  SET --> SDB[("Settlement DB")]
  REC --> PDB
  PAY --> PSP["Payment provider"]
  REC --> PSP
  CG & MG -.-> KC["Keycloak"]
  CG & MG -.-> RD[("Redis")]
  PAY -->|"append only"| AUD[("Audit store")]
```

## Payment states

```mermaid
stateDiagram-v2
  [*] --> PENDING: key stored
  PENDING --> CAPTURED: provider confirms
  PENDING --> DECLINED: provider declines
  PENDING --> PENDING: timeout, reconcile
  CAPTURED --> REFUNDED: refund
```

## Key decisions

| Decision | Reason | Price |
|---|---|---|
| Separate gateways for customers and merchants | Different risk, identity and load | Double deployment |
| Idempotency key stored in the payment database | Same transaction as the payment | Extra table and clean-up |
| Unknown result remains `PENDING` | A false "failed" leads to duplicate charges | Clients must handle 202 |
| Fail open for quotas | Payments matter more than exact limits | Overload protection must come from bulkheads |
| Only provider tokens, no card data | Reduces PCI DSS scope | Dependence on the provider |

## Capacity estimate

- In flight: 3,300 requests/s × 0.15 s ≈ 500 at the gateway.
- Redis: about 3,300 script calls/s, far below the limits of one node; redundancy for availability, not throughput.
- Payment database: 300 payments/s × about 4 writes ≈ 1,200 writes/s. This is the first bottleneck to examine.

## Failure behaviour

| Failure | Customer impact |
|---|---|
| One zone | None after detection; reserve capacity is required |
| Payment provider | "Payment pending" or clear message; orders can be viewed |
| Keycloak | Signed-in customers continue until token expiry |
| Redis | None; alert to operations |

## Review questions

1. What happens if the service crashes between the provider's confirmation and the database update?
2. How do you prove that an administrator cannot change audit entries?
3. Which quota protects the provider from us?
