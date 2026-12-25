# Common Docker Conventions

- Pin image versions; never use `latest`.
- Publish ports on `127.0.0.1` only. Without this, Docker publishes on all interfaces and may bypass host firewall rules.
- Backend services publish no ports.
- Infrastructure starts by default. Services that must first be built use the Compose profile `app`.
- Use health checks and `depends_on` with `condition: service_healthy` where an image offers a check.
- Override values in a local `.env` file, which Git ignores.

## Java images (for later implementation)

| Rule | Reason |
|---|---|
| Multi-stage build with `eclipse-temurin:21` | No build tools in the final image |
| Spring Boot layers | Fast rebuilds |
| Non-root user | Limits the effect of a compromise |
| `-XX:MaxRAMPercentage` | Heap follows the container limit |
| Exec form for `ENTRYPOINT` | The JVM receives SIGTERM and shuts down cleanly |

Local builds must work without a JDK installed on the host.
