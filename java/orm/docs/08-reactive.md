# 8. Reactive Data Access

JDBC blocks a thread for the whole of each call. Reactive drivers do not, but the usual JPA programming model does not carry over.

## Options

| | Spring Data R2DBC | Hibernate Reactive | JPA on virtual threads |
|---|---|---|---|
| Is it an ORM? | no, a row mapper | yes | yes |
| Persistence context, dirty checking | no | yes | yes |
| Associations | none | yes, with explicit async fetching | yes, with lazy loading |
| Programming style | `Mono` / `Flux` | `Uni` or `CompletionStage` | ordinary blocking code |
| Typical home | Spring WebFlux | Quarkus | any, Java 21 or later |

## What changes with R2DBC

| With JPA | With R2DBC |
|---|---|
| change a managed entity | save the new value explicitly |
| same row, same instance | a new instance per query |
| `order.getLines()` | a second query you write |
| `@Version` works | `@Version` works |
| transaction bound to a thread | transaction carried in the Reactor context |

The explicitness has a benefit: hidden N+1 queries cannot happen, though you can still write your own.

## Should you go reactive?

**Reasons for:** streaming results to clients, back-pressure from end to end, or an application that is already reactive throughout.

**Not reasons:** "it is faster". The database does the same work, and a single query is no quicker. Threads are also rarely the limit: database connections are, and going reactive does not add any.

For ordinary request/response services on Java 21 or later, **virtual threads with JDBC** give most of the thread savings and keep the ORM, readable stack traces and simple debugging. Limit concurrency at the connection pool, since thousands of virtual threads can queue there.

**One blocking call on an event-loop thread stalls many requests.** Never call JPA from a reactive pipeline without moving it to a suitable scheduler.

## Discussion questions

1. A WebFlux service calls a JPA repository. What symptoms appear under load?
2. What would you measure before approving a move from MVC and JPA to WebFlux and R2DBC?

**Practise:** [Lab 09](../labs/lab-09-reactive-r2dbc/README.md).
