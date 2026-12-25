# apisix

`config.yaml` with etcd, Admin API and status settings.

| File | Purpose |
|---|---|
| `config.yaml` | Start configuration with etcd and Admin API |
| `resources/` | Upstreams, consumer and routes, one file per object |
| `provision.sh` | Applies `resources/` through the Admin API |
| `split.sh` | Changes the share of v2 |
| `standalone/` | The same routes without etcd, for exercise 7 |

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
