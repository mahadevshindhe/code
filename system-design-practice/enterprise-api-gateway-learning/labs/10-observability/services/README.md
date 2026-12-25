# services

Order and payment services with adjustable faults.

Both services accept `POST /lab/faults` with an error rate and a delay. No gateway route leads there; use `../tests/fault.sh`.

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
