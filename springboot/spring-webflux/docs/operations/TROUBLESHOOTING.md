# Troubleshooting

Each entry is a problem this project actually hit while it was built: the symptom, how it was
diagnosed, the cause and the fix. Most generalize to any WebFlux application, and the
diagnosis steps are the reusable part.

- [Setup and environment](#setup-and-environment)
- [Threading and blocking](#threading-and-blocking), including [BlockHound](#blockhound)
- [Kafka](#kafka)
- [WebSocket and SSE](#websocket-and-sse)
- [Data stores](#data-stores)
- [Observability](#observability)
- [Performance](#performance)
- [Diagnostic toolbox](#diagnostic-toolbox)

## Setup and environment

| Symptom | Cause | Fix |
|---|---|---|
| `docker compose up` exits: `set POSTGRES_USER in .env` | No `.env` file | `cp .env.example .env` |
| Image build fails in `./mvnw`: `not found` or `\r` errors | `mvnw` checked out with CRLF line endings on Windows | `.gitattributes` forces LF; on an old checkout run `git add --renormalize .` |
| Image build fails: `MalformedInputException: Input length = 1` in `maven-resources-plugin` | A non-UTF-8 byte in a resource (here, written by a Windows tool defaulting to cp1252) | Find it: `python -c "open(f, encoding='utf-8').read()"` per file; save as UTF-8 |
| `docker compose up` fails for every profile after adding a service | `${VAR:?message}` is checked for the WHOLE file before profiles apply | Use `${VAR:-}` for profile-specific variables, and let the app fail fast |
| Startup seems to hang for many minutes, then continues | The host slept (laptop suspend); every container shows the same uptime jump | Check `docker inspect` StartedAt against log timestamps before debugging the app |

## Threading and blocking

### BlockHound

`BlockingOperationError: Blocking call! <method>` in a test means a blocking call ran on a
thread Reactor marks non-blocking: an event loop or `parallel()`.

1. Read the `Original Stack Trace` section and find the first frame from this code base or a library.
2. **Our code**: move the call off the event loop with
   `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())`, as `AuthService` does for
   bcrypt.
3. **A library's one-time lazy initialization** (loading a resource bundle, a first-use cache
   lock): allow exactly that method in `TestcontainersConfiguration` and write down why. Five are
   allowed today: the Hibernate Validator message bundle and metadata cache, the Prometheus and
   OTLP exemplar tracer lookup, the Mongo driver's stream lock, and Jackson's deserializer cache.
   These only show up under concurrency on a cold JVM.

**BlockHound reports nothing at all?** `BlockHound.builder().install()` does not load the Reactor
integration that marks event loops as non-blocking, so it silently checks nothing. Use
`BlockHound.install(...)`. `ApplicationIT#blockHoundIsActiveInTheIntegrationJvm` is the canary.

### A request runs on a driver's I/O thread

**Symptom** (found in the Stage 9 load test): Redis calls time out at 200 ms while Redis is idle,
every product read falls back to Postgres, and the R2DBC pool has over 100 waiters.

**Diagnosis**: per-thread CPU from two thread dumps taken 10 s apart under load (see the
[toolbox](#diagnostic-toolbox)). One `lettuce-epollEventLoop` thread had 37 s of CPU and was
writing HTTP response headers.

**Cause**: operators after a Redis call run on Lettuce's I/O thread. The app shares one Redis
connection, so one thread, and the rest of every request ran there.

**Fix**: `publishOn(Schedulers.parallel())` right after each Redis call (`RedisProductCache`,
`RedisRateLimiter`). The test `ProductApiIT#cachedReadsNeverContinueOnTheRedisIoThread` asserts
the thread name. BlockHound cannot catch this, because nothing blocks; one thread is just overloaded.

## Kafka

### Every outbox send stalls for 60 seconds

**Symptom**: integration tests hang, then pass; messages arrive about 60 s late.
**Diagnosis**: a thread dump showed the next `KafkaProducer.send()` waiting for metadata on the
`kafka-producer-network-thread`.
**Cause**: `Mono.fromFuture(kafka.send(...))` completes on the producer's I/O thread. The next
`send()` in `concatMap` then ran on that same thread and waited for metadata that only that
thread can fetch: a self-deadlock until `max.block.ms` (default 60 s).
**Fix** (`OutboxRelay`): `subscribeOn(boundedElastic)` for the send, `publishOn(parallel)` after
it, and `max.block.ms=5000`. A method that returns a future can still block its caller.

### The app in a container cannot reach the broker

**Symptom**: the containerized app logs connection errors to `localhost:9092`.
**Cause**: the broker hands clients its **advertised** address, and inside the app container
`localhost` is the app itself.
**Fix**: two listeners in `compose.yaml`: `PLAINTEXT://localhost:9092` for the host and
`INTERNAL://kafka:29092` for containers.

### `JoinGroup failed: This is not the correct coordinator` at startup

This is transient while `__consumer_offsets` is created on a fresh broker; the groups join a
few seconds later. Only investigate if it continues past a minute.

### A message lands on `<topic>.DLT`

Read the headers: `kafka_dlt-original-topic`, `kafka_dlt-exception-cause-fqcn`,
`kafka_dlt-exception-message`. Unreadable messages (`UnreadableMessageException`) go there
without retries; other failures go there after the retry back-off. Fix the cause, then replay
the record to its original topic. The consumers are idempotent, so a replay is safe.

## WebSocket and SSE

### A WebSocket closes with 1006 / 1005 instead of the status the server chose

**Cause**: an error on the main stream of `session.receive()` cancels the inbound side, and Reactor
Netty treats a cancelled inbound as the client leaving. It drops the connection before any close
frame is sent.
**Fix** (`PriceWebSocketHandler`): parse inside the `switchMap` inner stream and `onErrorResume`
there with `session.close(status)`. Errors never reach the main stream.
**Found by** temporary `.log()` operators on each stage, which showed `cancel()` on the inbound
before the error.

### A late error in an SSE stream returns no problem+json

That's expected: the response is committed when the first event is written, so headers cannot
change. `GlobalErrorWebExceptionHandler` returns the error to Netty, which terminates the stream.
Send an error event inside the stream if clients need to know why.

## Data stores

| Symptom | Cause | Fix |
|---|---|---|
| Mongo: `Can't find a codec for UUID` | Driver 5 has no default UUID representation | `spring.mongodb.representation.uuid: standard` |
| Mongo change stream errors in tests | Testcontainers 2 Mongo is not a replica set by default | `new MongoDBContainer(...).withReplicaSet()` |
| A timestamp read back from Mongo is not equal to the one saved | BSON dates keep milliseconds; Java `Instant` has nanoseconds | Truncate to millis when creating the document |
| R2DBC `save()` of a new entity issues an UPDATE | The id is app-assigned, so Spring Data treats the entity as existing | `R2dbcEntityTemplate.insert(...)` for new rows |
| Spring Data ignores a repository interface | It is nested inside another class | Make it a top-level interface |
| A joined transaction fails, then the next statement fails with "transaction is aborted" | A participant that failed marked the outer transaction rollback-only | Run the compensating write in a NEW transaction (see `InventoryCommandListener`) |

## Observability

| Symptom | Cause | Fix |
|---|---|---|
| Each saga hop is a separate trace in Tempo | The relay's poll loop has no parent span | Store `traceparent` with each outbox row; resume it in the relay (V5) |
| Grafana rate panels are empty right after start | OTLP pushes metrics every 60 s; `rate()` needs two samples | Wait 2 minutes |
| Metric names end in `_milliseconds` | OTLP's default base time unit | `management.otlp.metrics.export.base-time-unit: seconds` |
| Test logs fill with `Failed to export metrics ... Connection refused` | No collector in tests | `management.otlp.metrics.export.enabled: false` in the test profile |
| The `traceparent` flags are `02`, not `01` or `00` | W3C Trace Context Level 2: bit 1 means "random trace id" | Accept any flag byte |

## Performance

The app is slow under load, but CPU is not at 100%. Work through these in order:

1. **Pool waiters**: `r2dbc_pool_pending_connections` above 0 means requests are queueing for a
   connection. Ask what holds connections: `pg_stat_activity` with `state = 'idle in transaction'`
   and `Client/ClientRead` means Postgres is waiting **for the app** between statements.
2. **Thread CPU**: two thread dumps under load, diffed by each thread's `cpu=` value. One hot
   thread (a driver I/O thread) means serialized work; many busy C2 compiler threads mean the
   JVM is still warming up.
3. **Background backlog**: CPU staying high after the load stops means the saga is still catching
   up (orders `PENDING`, unpublished outbox rows).
4. **Shared hardware**: on one laptop VM the app, Kafka, Postgres, Mongo, the Grafana stack and the
   load generator compete for the same CPUs. Results there show bottlenecks; they do not size
   production.

## Diagnostic toolbox

```bash
# Thread dump of the containerized app (the JRE image has no jcmd): SIGQUIT prints it to stdout
docker kill --signal=QUIT reactive-commerce-app-1 && docker compose logs app | tail -500

# What Postgres sessions are doing
docker compose exec postgres sh -c 'psql -U $POSTGRES_USER -d commerce -c "
  SELECT state, wait_event_type, wait_event, now() - xact_start AS tx_age, left(query, 80)
  FROM pg_stat_activity WHERE datname = '\''commerce'\'' AND state <> '\''idle'\''"'

# Outbox and saga backlog
docker compose exec postgres sh -c 'psql -U $POSTGRES_USER -d commerce -c "
  SELECT (SELECT count(*) FROM orders WHERE status = '\''PENDING'\'') AS pending_orders,
         (SELECT count(*) FROM outbox_events WHERE published_at IS NULL) AS unpublished"'

# One order's trace id, then open it in Grafana > Explore > Tempo
docker compose exec postgres sh -c 'psql -U $POSTGRES_USER -d commerce -tAc "
  SELECT traceparent FROM outbox_events WHERE message_key = '\''<order-id>'\'' AND event_type = '\''OrderPlaced'\''"'
```

To see what a Reactor chain does, add `.log("label")` before and after the suspect operator. It
prints every signal: `onSubscribe`, `request`, `onNext`, `cancel`, `onError`. Remove it afterwards.
