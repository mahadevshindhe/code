# API reference

Base URL: `http://localhost:8080`. No authentication. All responses are JSON.

## Common behavior

**Tracing.** Send `x-trace-id` to set the trace ID; otherwise the server
generates a UUID. It is returned in the `x-trace-id` response header and
included in the request's log lines.

**Request bodies.** Limited to 64,000 bytes. An empty body is treated as `{}`.
The `content-type` header is not checked.

**Errors.** Every error has the shape `{"error": "<message>"}`.

| Status | `error` | When |
|---|---|---|
| `404` | `NOT_FOUND` | Unknown path, or wrong method for a known path |
| `413` | `PAYLOAD_TOO_LARGE` | Body exceeds 64,000 bytes |
| `500` | `TIMEOUT` | Order lookup finished after its 1.5 s deadline |
| `500` | Exception message | Any other failure, including malformed JSON or a `null` body |
| `503` | `DRAINING` | Request arrived on an open connection during shutdown |

## GET /healthz

```bash
curl -i http://localhost:8080/healthz
```

```json
{"status":"ok","eventLoopP99Ms":34.6,"rssMb":52}
```

| Field | Meaning |
|---|---|
| `status` | Always `ok` when the server answers normally |
| `eventLoopP99Ms` | 99th percentile event-loop delay since startup, in milliseconds |
| `rssMb` | Resident memory of the process, in MB |

The delay is sampled on a 20 ms timer, so an idle server does not report zero.

## GET /orders/{orderId}/summary

`orderId` may contain letters, digits, `_` and `-`. Other characters give `404`.

```bash
curl -i -H "x-trace-id: tr-101" http://localhost:8080/orders/ORD-42/summary
```

```json
{
  "order": {"orderId": "ORD-42", "status": "CONFIRMED", "totalCents": 12900},
  "payment": {"state": "CAPTURED"}
}
```

The data is simulated: every valid ID returns the same status, total and payment.

## POST /jobs/hash

| Body field | Type | Rules |
|---|---|---|
| `iterations` | integer, optional | Clamped to 1–5,000,000. Missing or non-integer values become 100,000 |

```bash
curl -i -X POST http://localhost:8080/jobs/hash \
  -H "content-type: application/json" \
  -d '{"iterations":200000}'
```

```json
{"iterations":200000,"checksum":283952252}
```

`iterations` in the response is the value actually used. The checksum is
deterministic and is not a cryptographic hash.

## POST /streams/normalize

| Body field | Type | Rules |
|---|---|---|
| `lines` | array, optional | Elements are converted to strings. Anything but an array becomes `[]` |

```bash
curl -i -X POST http://localhost:8080/streams/normalize \
  -H "content-type: application/json" \
  -d '{"lines":["  hello world ","","foo"]}'
```

```json
{"count":2,"normalized":["HELLO WORLD","FOO"]}
```

Each line is trimmed and uppercased, and blank lines are dropped. `count` is the
number of lines returned. Lines holding JSON are uppercased as plain text too.
