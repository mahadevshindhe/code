# Lab 06 – A typed service, end to end (topics 22, 25, 39–42, 44, 50)

Docs: [05-runtime-async-services.md](../../docs/05-runtime-async-services.md), [06-architecture-at-scale.md](../../docs/06-architecture-at-scale.md) (topic 50 is the blueprint)

This lab assembles the earlier ones into the reference architecture from topic 50, with no framework: Node's `http` module, Zod at the boundary, and the lab 03 domain behind ports.

```
src/main.ts        composition root: config → adapters → use case → HTTP server, graceful shutdown
src/config.ts      env parsed with Zod, fail fast                         (topic 39)
src/contracts.ts   request/response DTO schemas, exportable as JSON Schema (topic 40)
src/http.ts        parse → use case → one error mapper → problem+json;
                   body limit, per-request timeout, request-id context     (topics 22, 26, 37, 42)
src/adapters.ts    in-memory repository + price catalog (the ports' implementations)
../lab-03-domain-modelling/domain.ts   the domain and the placeOrder use case (pure; imports only zod)
```

```bash
npm run start:lab06                     # PORT=3000 by default
curl -i -X POST localhost:3000/orders -H 'content-type: application/json' \
  -d '{"customerId":"0c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f","lines":[{"sku":"ABC-001","quantity":3}]}'
node --test lab-06-service/service.test.ts
```

## Exercises

**6.1 Happy path (topics 40, 50).** Place an order and read it back through `Location`. Why does `totalMinor` travel as a string? Validate the response with the `OrderResponse` schema, as a client would.

**6.2 Error mapping (topics 21, 26).** Produce each of 400 (validation and malformed JSON), 413, 415, 422 and 404. Check that all of them are `application/problem+json`, mapped in **one** place in `http.ts`, and that validation returns every field error at once.

**6.3 Timeouts and leaks (topics 37, 45).** Make the use case slow and see a 503; make it throw an error whose message contains SQL and check the client sees only "internal error" while the log has the detail.

**6.4 Request context (topic 42).** Send `x-request-id` and find it in the access log line and the response header. How would you swap the `log` function for `pino` without touching `http.ts`?

**6.5 Config (topic 39).** Start with `PORT=http LOG_LEVEL=loud`. Read the error.

**6.6 Contract export (topic 40).** Print `z.toJSONSchema(PlaceOrderRequest)`. Where would it go in an OpenAPI document?

**6.7 Dependency rule (topic 44).** The test asserts `domain.ts` imports only `zod`. Add `import "node:fs"` to it and watch the test fail. What tool would enforce this across a whole repository?

**6.8 Stretch.** Replace `InMemoryOrderRepository` with a Postgres adapter (for example with `pg` or Kysely) **without changing any file but `adapters.ts` and `main.ts`**. If you need to change the domain or `http.ts`, a port leaked.

## Check yourself
- Which file is the only one that knows concrete classes? Why does that matter for tests? (topic 25)
- Why is the domain allowed to import `zod` but not `node:http`? Would you allow it? (topics 22, 44)
- What would change to deploy this to a serverless platform? (topics 30, 41)
