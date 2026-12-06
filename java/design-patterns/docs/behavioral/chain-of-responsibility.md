# Chain of Responsibility

> **Category:** Behavioral · **Reference:** [refactoring.guru/design-patterns/chain-of-responsibility](https://refactoring.guru/design-patterns/chain-of-responsibility)

## Intent
Pass a request along a chain of handlers. Each handler decides either to process the request or to pass it to the next handler.

## Problem (before)
One method performs authentication, authorisation and validation.

```java
if (token invalid)                 return "401 Unauthorized";
if (admin path && role != ADMIN)   return "403 Forbidden";
if (body blank)                    return "400 Bad Request";
return "200 OK";
```

- The order is hard-coded, and individual checks can't be reused, reordered or skipped.
- The method grows with every rule (rate limiting, caching, ...).

## Solution (after)
Each check becomes a `Handler`. A handler returns an error to stop the chain, or `null` to pass the request on. Chains are assembled at runtime.

```java
Handler chain = new AuthHandler(tokens);
chain.linkWith(new RoleHandler()).linkWith(new BodyHandler());
chain.handle(request);

Handler publicApi = new BodyHandler();   // a different chain, same handlers
```

## Structure
```mermaid
classDiagram
    class Handler {
        <<abstract>>
        -next: Handler
        +linkWith(next) Handler
        +handle(req)
        #check(req)
    }
    Handler <|-- AuthHandler
    Handler <|-- RoleHandler
    Handler <|-- BodyHandler
    Handler o--> Handler : next
```

> Real-world examples: Servlet `Filter` chains, Spring Security's `SecurityFilterChain`, logging frameworks' appender hierarchies.

## When to use
- Requests must be processed in various ways, and the handlers or their order are known only at runtime.
- Several handlers must run in a particular order.

## Pros and cons
| Pros | Cons |
|---|---|
| Control the order of handling | A request may reach the end unhandled |
| Single Responsibility: one check per class | Debugging flows through many objects |
| Open/Closed: new handlers, no edits | |

**Related:** [Decorator](../structural/decorator.md) has a similar structure, but decorators can't stop the flow. [Command](command.md) can make requests into objects that travel along the chain. Often used with [Composite](../structural/composite.md), passing a request up to parent nodes.

## Code
- Before: [`RequestProcessor.java`](../../src/main/java/com/designpatterns/behavioral/chainofresponsibility/before/RequestProcessor.java)
- After: [`Handler.java`](../../src/main/java/com/designpatterns/behavioral/chainofresponsibility/after/Handler.java)
- Tests: [before](../../src/test/java/com/designpatterns/behavioral/chainofresponsibility/before/RequestProcessorTest.java) · [after](../../src/test/java/com/designpatterns/behavioral/chainofresponsibility/after/HandlerTest.java)
