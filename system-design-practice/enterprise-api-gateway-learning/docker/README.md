# Shared Docker Configuration

Configuration used by more than one lab. Lab-specific files live in the lab itself.

| Folder | Content | Status |
|---|---|---|
| [common](common/README.md) | Conventions for Compose files and images | Documented |
| [monitoring](monitoring/README.md) | Prometheus, alerts, Grafana data source, collector | Baseline present |
| [keycloak](keycloak/README.md) | Conventions for realm imports | Documented |
| [redis](redis/README.md) | Settings for rate limiting and caching | Documented |
| [postgres](postgres/README.md) | Conventions for databases and users | Documented |

All credentials in Compose files are **lab defaults** and must not be used elsewhere.
