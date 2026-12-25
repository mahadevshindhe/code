# dashboards

Provisioned Grafana dashboards: overview, route, resource.

| File | Level | Question |
|---|---|---|
| `overview.json` | 1 | Is something wrong, and on which route? |
| `route.json` | 2 | Is it the gateway or the service? |
| `resources.json` | 3 | Is the process short of CPU, memory or threads? |

Grafana loads the files at start-up; changes in the browser are not saved.

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
