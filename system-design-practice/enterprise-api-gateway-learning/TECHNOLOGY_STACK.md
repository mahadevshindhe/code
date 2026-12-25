# Technology Stack

Versions were checked on **24 December 2026** against release pages, Maven Central and container registries. They are pinned; review them before starting a lab.

## Application

| Component | Version | Reason |
|---|---|---|
| Java | 21 LTS | Required by the learning goal; supported by the chosen Spring Boot version |
| Spring Boot | 4.2.1 | Current stable line. Boot 3.5 was the last 3.x line, and its open-source support ended in June 2026 |
| Spring Cloud | 2026.0.1 | Release train for Boot 4.2.x |
| Spring Cloud Gateway | 5.1.1 | Managed by the release train |
| Spring Cloud CircuitBreaker | 5.1.0 | Managed by the release train; brings Resilience4j |
| Testcontainers | 2.0.5 | Managed by Spring Boot |
| WireMock | 3.13.3 | Latest stable; 4.x is still beta |
| Maven | Wrapper per project | Independent of local installation |

Import the Boot and Cloud BOMs, and set no version for managed libraries.

### Consequences of Spring Boot 4

- Gateway starter: `spring-cloud-starter-gateway-server-webflux`. Properties start with `spring.cloud.gateway.server.webflux`. Many online examples, and some passages of the reference documentation, still show the old prefix `spring.cloud.gateway`.
- Starter names changed, for example `spring-boot-starter-webmvc` and `spring-boot-starter-security-oauth2-resource-server`.
- Tracing uses `spring-boot-starter-opentelemetry`.
- Testcontainers 2.x renamed its module artifacts, for example `testcontainers-postgresql`.
- Boot 4 uses Jackson 3 by default. Use WireMock as a container or as `wiremock-standalone` to avoid library conflicts.

## Gateways and infrastructure

| Component | Image | License of the open-source project |
|---|---|---|
| Kong Gateway OSS | `kong:3.9.5` | Apache-2.0 |
| Apache APISIX | `apache/apisix:3.21.0-debian` | Apache-2.0 |
| Traefik Proxy | `traefik:v3.8.3` | MIT |
| etcd | `quay.io/coreos/etcd:v3.6.18` | Apache-2.0 |
| Keycloak | `quay.io/keycloak/keycloak:26.8.4` | Apache-2.0 |
| Redis | `redis:8.12.2-alpine` | Choice of RSALv2, SSPLv1 or AGPLv3 since Redis 8 |
| PostgreSQL | `postgres:18.7-alpine` | PostgreSQL License |
| Nginx | `nginx:1.30-alpine` | BSD-2-Clause |
| Prometheus | `prom/prometheus:v3.17.0` | Apache-2.0 |
| Grafana | `grafana/grafana:13.4.1` | AGPLv3 |
| OpenTelemetry Collector | `otel/opentelemetry-collector-contrib:0.167.0` | Apache-2.0 |
| Jaeger | `jaegertracing/jaeger:2.23.0` | Apache-2.0 |
| WireMock | `wiremock/wiremock:3.13.3` | Apache-2.0 |

License information is a pointer for your own review, not legal advice.

### Version notes

- **Kong**: official OSS images end with the 3.9 series. The `kong/kong-gateway` images from 3.10 onwards are the Enterprise distribution. Before using Kong OSS in production, clarify how you obtain security updates.
- **Redis**: check the license choice with your legal team. Valkey is a BSD-licensed fork worth evaluating.
- **PostgreSQL 18**: the image expects its volume at `/var/lib/postgresql`, not at `/var/lib/postgresql/data`.
- **Traefik**: older versions fail with Docker Engine 29 because of its minimum API version. The pinned version is newer than the fix.
- **Jaeger 2**: built on the OpenTelemetry Collector and accepts OTLP directly.

## Ports

| Port | Use | Labs |
|---|---|---|
| 8080 | Spring Cloud Gateway or load balancer | 01–04, 08–13 |
| 8000 / 8001 | Kong proxy / Admin API | 05 |
| 9080 / 9180 | APISIX proxy / Admin API | 06 |
| 8088 / 8443 / 8089 | Traefik HTTP / HTTPS / dashboard | 07 |
| 8180 | Keycloak | 02, 13 |
| 8090 | WireMock admin | 04 |
| 9090 / 3000 | Prometheus / Grafana | 09, 10, 13 |
| 16686 | Jaeger | 11, 13 |

## Prerequisites

| Tool | Minimum | Check |
|---|---|---|
| JDK | 21 | `java -version` |
| Docker Engine with Compose v2 | Recent version | `docker compose version` |
| Git | Any current version | `git --version` |
| RAM for Docker | 4 GB; 8 GB for Lab 13 | Docker Desktop settings |
| `jq`, k6 | Optional | k6 can also run as a container |

A newer JDK can compile for Java 21 through `maven.compiler.release=21`. Images use Java 21 in every case.

### Windows

1. Enable WSL 2 with `wsl --install`, then restart.
2. Install Docker Desktop with the WSL 2 backend and start it before each lab.
3. Install PowerShell 7 and a JDK 21, for example `winget install EclipseAdoptium.Temurin.21.JDK`.
4. In PowerShell use `curl.exe`. In Windows PowerShell 5.1, `curl` is an alias for `Invoke-WebRequest`.
5. Keep the repository in a short path, or enable long paths: `git config --global core.longpaths true`.

```powershell
java -version
docker version
docker compose version
Get-NetTCPConnection -State Listen -LocalPort 8080 -ErrorAction SilentlyContinue
```

### Linux and macOS

```bash
java -version
docker version
docker compose version
lsof -iTCP:8080 -sTCP:LISTEN
```

## Upgrade policy

1. Upgrade Spring Boot and Spring Cloud together, following the release-train table.
2. Change one infrastructure image at a time and run the affected lab's tests.
3. Record the change and its reason in this file.
