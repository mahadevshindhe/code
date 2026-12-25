# Reference Architecture: E-Commerce API Platform

A read-heavy platform with extreme peaks, in contrast to the integrity-driven [FinTech platform](../fintech-api-platform/README.md).

## Requirements

| Type | Requirement |
|---|---|
| Load | 2,000 requests/s normally, 25,000 at a sale start |
| Ratio | About 95% reads |
| Availability | 99.9%; checkout has priority over browsing |
| Freshness | Prices at most 60 s old, stock checked at checkout |
| Clients | Web, app, marketplace partners |

## Architecture

```mermaid
flowchart TB
  C["Web and app"] --> CDN["CDN, catalogue cached 60 s"]
  P["Marketplace partners"] --> G
  CDN -->|"cache miss, personal requests"| G["API gateway<br/>priority classes"]
  G --> WB["Web BFF"]
  G --> MB["Mobile BFF"]
  G --> PA["Partner API"]
  WB & MB --> CAT["Catalogue"]
  WB & MB --> CART["Cart"]
  WB & MB --> CHK["Checkout"]
  WB & MB --> REC["Recommendations"]
  PA --> CAT
  CAT --> CC[("Redis cache")]
  CART --> CR[("Redis cart")]
  CHK --> DB[("PostgreSQL")]
  CHK --> INV["Inventory"]
```

## Priority classes

| Class | Routes | Overload behaviour |
|---|---|---|
| Critical | Checkout, payment, login | Reserved capacity |
| Normal | Catalogue, cart | Cached or slightly stale data |
| Optional | Recommendations, reviews | Switched off first |

## Key decisions

| Decision | Reason | Price |
|---|---|---|
| Cache at the CDN, not in the gateway | Removes most of the load before our platform | Invalidation and 60 s staleness |
| BFF for each client type | Screens need different data; team autonomy | More services |
| Check stock at checkout, not in the catalogue | Avoids a hot spot | Item may be sold out at the end |
| Scale before the sale starts | Autoscaling reacts too slowly | Cost of reserve |
| Waiting room at the edge | Limits admission to capacity | Visible waiting time |

## Capacity estimate

With a cache hit ratio of 90%, 2,500 of 25,000 requests/s reach the gateway. At 80% it is 5,000, twice as much. The **hit ratio** is therefore a key operating metric and belongs on the overview dashboard.

## Failure behaviour

| Failure | Customer impact |
|---|---|
| Recommendations | Section is hidden |
| Catalogue service | CDN serves stale content (`stale-if-error`) |
| Redis cache | Higher latency; protect the database with a bulkhead |
| Inventory | Accept orders with later confirmation, if the business agrees |

## Related labs

[Lab 03](../../labs/03-redis-rate-limiting/README.md) for quotas, [Lab 04](../../labs/04-resilience-and-circuit-breaker/README.md) for degradation, [Lab 09](../../labs/09-canary-and-blue-green/README.md) for safe releases before a sale.

## Review questions

1. How do you prevent a cache expiry from sending 25,000 requests/s to the catalogue (cache stampede)?
2. Who decides to switch off recommendations: a person or a rule?
3. How do you separate partner traffic from customer traffic?
