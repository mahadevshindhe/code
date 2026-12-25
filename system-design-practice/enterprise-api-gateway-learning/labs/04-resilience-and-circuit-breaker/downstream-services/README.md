# downstream-services

WireMock mappings that simulate success, delay, errors and flapping.

The behaviour of the recommendation service is a WireMock scenario: `Started` (normal), `slow` (5 s) or `error` (500).

```bash
curl -X PUT http://localhost:8090/__admin/scenarios/recommendations/state -H "Content-Type: application/json" -d '{"state":"slow"}'
```

Order `flaky` answers 503 and 200 in turn. A payment of 20.00 takes 5 seconds.

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
