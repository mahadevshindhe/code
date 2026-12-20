# Saga Pattern

> Status: DONE. Notes only, no runnable code.

## 1. Concept

A saga is a business transaction that spans several services, split into a **sequence of local transactions**. Each service commits its own step. If a later step fails, the saga runs **compensating transactions** that undo the earlier steps in business terms.

It exists because each microservice owns its database, so one ACID transaction cannot cover them all, and [two-phase commit](../two-phase-commit) is usually unavailable or too fragile.

```
Forward:      T1 create order ──► T2 reserve stock ──► T3 charge card ──► T4 arrange shipping
                                                            ✗ declined
Compensate:   C1 cancel order ◄── C2 release stock ◄────────┘
```

### What you keep and what you give up

| ACID property | In a saga |
|---|---|
| **Atomicity** | Replaced by "all steps complete, or the completed ones are compensated" |
| **Consistency** | Each local transaction keeps its own invariants; global state is consistent *eventually* |
| **Isolation** | **Lost.** Other requests see intermediate states |
| **Durability** | Kept: each step commits locally |

### Three kinds of step

| Type | Meaning | Example |
|---|---|---|
| **Compensatable** | Can be undone later | Reserve stock, authorize a card |
| **Pivot** | The go/no-go point; once it commits, the saga must finish | Capture the payment |
| **Retryable** | Comes after the pivot and must eventually succeed, so it is retried instead of compensated | Send confirmation, create shipment |

Order steps as *compensatable → pivot → retryable*. Put steps that are hard to undo, and likely failures, so that as little as possible ever needs compensating.

### Compensation is not rollback

A rollback makes it look as if nothing happened. A compensation is a **new** transaction: a refund is visible on the statement, and an email can only be followed by an apology. Some actions cannot be compensated, so do them last.

## 2. Why It Matters for an Architect

- **It is the default answer for consistency across microservices,** and a frequent reason to reconsider service boundaries: if two services always change together, merging them removes the saga.
- **Availability improves** over 2PC: no locks are held across services, and a slow participant delays only its own saga.
- **Intermediate states become part of the product.** "Payment pending" needs a screen, an API status and a support process.
- **Failure handling is most of the work.** Each step needs a compensation, a timeout, a retry policy and an owner for the case where compensation itself fails.
- **It rests on other patterns:** [idempotency](../idempotency) for retries and the [transactional outbox](../../06-messaging-and-streaming/transactional-outbox) so that "commit the step" and "tell the next service" cannot come apart.

## 3. Scenario: Choreography

No coordinator. Each service reacts to events and publishes its own.

```
Order ──OrderPlaced──► Inventory ──StockReserved──► Payment ──PaymentCaptured──► Shipping
  ▲                        ▲                           │
  └──────OrderCancelled    └──────PaymentDeclined──────┘
         (on StockReleased)
```

- **Good:** nothing extra to run, loose coupling, easy to add a passive listener.
- **Bad:** the process exists only in people's heads. Nobody can answer "where is order 42?" without tracing. Adding a step changes several services, and cyclic event dependencies creep in.
- **Use for** two to four steps with a stable flow. The same flow from the events side is covered in [Event-Driven Architecture](../../06-messaging-and-streaming/event-driven-architecture).

## 4. Scenario: Orchestration

One component holds the process, sends commands and records progress.

```
                    ┌────────► Inventory: ReserveStock  ──► StockReserved
Order orchestrator ─┼────────► Payment:   CapturePayment ──► PaymentDeclined
 (state machine)    └────────► Inventory: ReleaseStock  ──► StockReleased
```

| State | On success | On failure |
|---|---|---|
| `RESERVING_STOCK` | → `CHARGING` | → `CANCELLED` |
| `CHARGING` (pivot) | → `SHIPPING` | → `RELEASING_STOCK` |
| `RELEASING_STOCK` | → `CANCELLED` | retry, then alert |
| `SHIPPING` (retryable) | → `COMPLETED` | retry, then alert |

- The orchestrator must **persist its state before sending the next command**, or a crash loses the saga. State change and outgoing command go into one local transaction through the outbox.
- It should hold the *process* only. Business rules stay in the services, otherwise it becomes a "god service".

```sql
CREATE TABLE saga_instance (
    saga_id     UUID PRIMARY KEY,
    type        VARCHAR(64) NOT NULL,
    state       VARCHAR(64) NOT NULL,
    payload     JSONB       NOT NULL,
    version     BIGINT      NOT NULL,          -- optimistic locking against concurrent replies
    deadline_at TIMESTAMPTZ                    -- a poller picks up sagas stuck past this time
);
```

| | Choreography | Orchestration |
|---|---|---|
| Control | Distributed across services | One place |
| Visibility | Needs tracing | Query the saga state |
| Coupling | Services know each other's events | Orchestrator knows every service |
| Changing the flow | Touches several services | Touches the orchestrator |
| Best for | Few steps, simple flow | Many steps, branching, timeouts, human tasks |

## 5. Scenario: Failures Inside the Saga

| Failure | Response |
|---|---|
| Step fails for a **business** reason (card declined) | Do not retry. Compensate completed steps |
| Step fails for a **technical** reason (503) | Retry with back-off. Compensate if before the pivot and retries run out |
| Step **times out** | Outcome unknown. Retry with the same idempotency key or query the status |
| **Compensation fails** | Keep retrying; it must eventually succeed. Then alert a human with full context |
| **Orchestrator crashes** | Restart from persisted state; participants deduplicate repeated commands |
| **Compensation arrives before its action** (reordered or timed-out request) | Record the compensation, and refuse the late action when it arrives |

The last case is easy to miss: after a timeout the orchestrator sends `ReleaseStock`, but the original `ReserveStock` is still in a queue. Without a record of the release, the reservation is made and never freed. So compensations must be **idempotent** and **safe when there is nothing to undo**.

## 6. Scenario: Living Without Isolation

Two sagas touching the same data can cause lost updates, dirty reads and non-repeatable reads. Countermeasures:

| Countermeasure | How | Example |
|---|---|---|
| **Semantic lock** | Mark the record as in progress; others wait or fail | Order status `APPROVAL_PENDING` blocks edits |
| **Commutative updates** | Operations give the same result in any order | `reserved += 2` and `reserved -= 2` rather than `reserved = 5` |
| **Pessimistic view** | Reorder steps so a dirty read does least harm | Reduce available credit first, restore it last |
| **Reread value** | Check that nothing changed before writing | `UPDATE … WHERE version = ?` |
| **Version file** | Log operations and apply them in the right order | Cancel received before authorize |
| **By value** | Choose the mechanism by business risk | Saga for small orders, stricter flow for large ones |

**Reservation** is the most useful in practice: move stock from *available* to *reserved* with an expiry instead of selling it outright. Expired reservations free themselves even if the saga disappears.

### TCC: Try, Confirm, Cancel

TCC makes reservation the protocol. **Try** reserves resources in every service, **Confirm** makes them final, **Cancel** releases them. Isolation is better because nothing is final until Confirm, but every service must implement three operations.

## 7. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Saga vs 2PC | Saga: available, no global locks, no isolation | 2PC: atomic, blocking, needs support in every resource |
| Saga vs merging services | Saga: independent services, complex failures | One service: a local transaction, less autonomy |
| Style | Choreography: light, hard to follow | Orchestration: visible, a central component |
| Orchestrator | Own state machine: few dependencies, you build timers and retries | Workflow engine: durable timers, history and retries included, platform to run |
| On late failure | Compensate (backward recovery) | Retry until done (forward recovery), after the pivot |

## 8. Anti-patterns

- **Using a saga where one local transaction would do.**
- **Forgetting compensations,** or testing only the happy path.
- **Publishing events outside the local transaction.** A crash in between stalls the saga for good.
- **Irreversible steps early:** emailing "your order is confirmed" before payment.
- **No timeout:** a saga waiting forever for a reply holds its reservations forever.
- **Synchronous call chains** (A calls B calls C) labelled a saga: they multiply latency and failure rates and lose progress on a crash.
- **Hiding intermediate states** from the UI.

## 9. Java / Spring Toolkit

| Need | Tool |
|---|---|
| Durable workflow engine | Temporal Java SDK, Camunda 8 (Zeebe), Conductor |
| Saga frameworks | Axon Framework, Eventuate Tram Sagas, Apache Seata (Saga and TCC modes), Apache Camel Saga EIP |
| Own orchestrator | Spring State Machine or an enum + JPA entity with `@Version`, plus outbox |
| Reliable events | Spring Modulith event publication registry, Debezium outbox router |
| Tracing | OpenTelemetry, with the saga id as a span attribute and log field |

```java
// Temporal: workflow code is replayed from its history after a crash, so progress is never lost.
public class OrderWorkflowImpl implements OrderWorkflow {

    private final OrderActivities steps = Workflow.newActivityStub(
            OrderActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(10))
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setMaximumAttempts(5)
                            .setDoNotRetry(CardDeclinedException.class.getName())
                            .build())
                    .build());

    @Override
    public void placeOrder(Order order) {
        Saga saga = new Saga(new Saga.Options.Builder().build());
        try {
            // Registered BEFORE the step: if it times out it may still have happened.
            // releaseStock must therefore accept "nothing was reserved".
            saga.addCompensation(steps::releaseStock, order.id());
            steps.reserveStock(order.id(), order.items());

            steps.capturePayment(order.id(), order.total());   // pivot
        } catch (ActivityFailure e) {
            saga.compensate();                                 // runs in reverse order
            throw e;
        }
        steps.createShipment(order.id());                      // retryable: give it unlimited attempts
    }
}
```

In real code `createShipment` uses a second activity stub without `setMaximumAttempts`, because it comes after the pivot. If `capturePayment` can time out with an unknown result, register a refund compensation for it too, or query the provider before compensating.

## 10. Design Checklist

- [ ] Checked whether a service boundary change removes the need for a saga
- [ ] Every step classified: compensatable, pivot or retryable
- [ ] Every compensatable step has an idempotent compensation that tolerates "nothing to undo"
- [ ] Steps and events committed together (outbox), and consumers deduplicate
- [ ] Timeouts and retry policy per step; business and technical errors separated
- [ ] Isolation risks listed with a countermeasure for each
- [ ] Pending states visible in the API and UI
- [ ] Stuck-saga alert, plus a tool for operators to retry or compensate
- [ ] Failure at every step covered by tests

---

## 11. Interview Questions

1. **What is a saga?**
   A sequence of local transactions across services, with a compensating transaction for each step so a failure can be undone in business terms.

2. **Choreography or orchestration?**
   Choreography for short, stable flows. Orchestration when there are many steps, branches or timeouts, or when you need to see the state of the process.

3. **Which ACID property does a saga lack, and what do you do about it?**
   Isolation. Use semantic locks, reservations, commutative updates, version checks and careful step order.

4. **What is the pivot transaction?**
   The point of no return. Before it, failures are compensated; after it, steps are retried until they succeed.

5. **What if a compensation fails?**
   Retry with back-off since it must eventually succeed, then raise an alert for manual repair. Compensations must be idempotent for this to be safe.

6. **Saga vs 2PC?**
   2PC gives atomic commit but holds locks and blocks if the coordinator fails. A saga commits at each step, stays available, and accepts visible intermediate states.

7. **How do you stop a saga from stalling after a crash?**
   Save state and outgoing message in one transaction (outbox), set deadlines, and have a poller or workflow engine resume sagas that pass them.

8. **Design checkout with inventory, payment and shipping.**
   Reserve stock with an expiry, capture payment as the pivot, then create the shipment with retries. On decline, release the stock and cancel the order. Orchestrate it, and pass the order id as the idempotency key.

---

## 12. References

- Garcia-Molina, Salem, *Sagas* (ACM SIGMOD 1987)
- Chris Richardson, *Microservices Patterns*, ch. 4 (Managing Transactions with Sagas), and microservices.io
- Frank, Zahle, *Semantic ACID Properties in Multidatabases Using Remote Procedure Calls and Update Propagations* (1998): source of the countermeasures
- Pat Helland, *Life Beyond Distributed Transactions* (2007)
- Caitie McCaffrey, *Applying the Saga Pattern* (GOTO 2015)
- Bernd Rücker, *Practical Process Automation*
- Temporal documentation, *Saga* (Java SDK)
