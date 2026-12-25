# Blue-Green Deployment

## 1. What is the concept?

Two complete environments exist: blue serves traffic while green receives the new version. A switch at the gateway moves all traffic at once, and back if needed.

## 2. Why is it required?

Some systems cannot run mixed versions for long, or have too little traffic for a meaningful canary.

## 3. Business problem it solves

Near-zero downtime and a rehearsed, fast rollback, which suits fixed release windows and regulated change.

## 4. Architecture and design

| Aspect | Blue-green | Canary | Rolling |
|---|---|---|---|
| Exposure | 0 or 100% | Gradual | Gradual by instance |
| Extra capacity | About double | Small | Small |
| Rollback | Switch back | Weight to 0 | Redeploy |
| Mixed versions | Brief | Extended | Brief |

The database is normally **shared**, so schema changes still need expand-and-contract.

## 5. How it works internally

1. Deploy to green and wait for readiness.
2. Smoke-test green through a private route (for example a header).
3. Warm caches and connection pools.
4. Switch the gateway route atomically.
5. Drain blue, keeping it ready for the rollback window.

"Atomic" is per gateway instance. With several gateways there is a short period in which they disagree, so both versions must tolerate it.

## 6. Real-world enterprise example

A stock-trading back office deploys after market close. Green is verified with a synthetic trade through a private header route, traffic is switched, and blue stays available until the next close.

## 7. Architecture diagram

```mermaid
flowchart LR
  U["Users"] --> G["Gateway route"]
  T["Smoke tests<br/>X-Env: green"] --> G
  G ==>|"active"| B["Blue v1"]
  G -.->|"test only, then switch"| N["Green v2"]
  B --> DB[("Shared database<br/>compatible schema")]
  N --> DB
```

## 8. Advantages and disadvantages

**Advantages**

- Simple model and fast rollback
- The new version is tested in place

**Disadvantages**

- Double capacity during release
- Every user is exposed at the same moment

## 9. Design considerations

- Define the point of no return: after a contracting migration, switching back fails.
- Move scheduled jobs and message consumers too, so that both colours do not run them.
- Drain long-lived connections such as WebSockets.

## 10. Common mistakes and anti-patterns

| Mistake | Consequence and correction |
|---|---|
| Forgetting background consumers | Green processes live messages before the switch |
| DNS as the switch | Caches delay it for an unknown time; switch at the gateway |
| Deleting blue immediately | Removes the rollback |

## 11. When to use and when not to use

**Good fit**

- Low traffic, strict windows, need for simple rollback

**Poor fit or caution**

- Large stateful fleets where double capacity is too costly
- Uncertain performance changes, better seen by canary

## 12. Related practical labs

- [Lab 09 – Canary and Blue-Green](../../labs/09-canary-and-blue-green/README.md)

## 13. Interview questions

1. **How do you handle database changes?**<br/>Expand, deploy, migrate, and contract only after the rollback window closes.
2. **What makes rollback unsafe?**<br/>Data written by green that blue cannot read.
3. **Can you combine the two approaches?**<br/>Yes: shift traffic between blue and green by weight.

---

[Repository index](../../README.md) · [Learning roadmap](../../LEARNING_ROADMAP.md)
