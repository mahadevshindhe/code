# Lab 04: Spring Boot Integration

**Goal:** start the Customer Relationship Graph Service against the Dockerised Neo4j and understand what Spring Boot auto-configures.
**Time:** 45 minutes. **Prerequisites:** Lab 01 done, JDK 21 and Maven 3.9+ installed. **Reference:** [docs/08 Spring Data Neo4j](../../docs/08-spring-data-neo4j.md).

## 1. Check the toolchain

```powershell
java -version     # 21.x
mvn -v            # 3.9.x, and "Java version: 21"
```

If several JDKs are installed, point Maven at 21 for this shell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

## 2. The dependencies (`spring-boot-project/pom.xml`)

| Dependency | What it brings |
|---|---|
| `spring-boot-starter-data-neo4j` | Neo4j Java Driver 5.x, Spring Data Neo4j 7.5 (SDN), `Neo4jClient`, `Neo4jTemplate`, `Neo4jTransactionManager` |
| `spring-boot-starter-web` | REST controllers |
| `spring-boot-starter-validation` | `@Valid`, `@NotBlank`, ... |
| `spring-boot-starter-actuator` | `/actuator/health`, including a Neo4j health indicator |
| `springdoc-openapi-starter-webmvc-ui` | Swagger UI |

## 3. Configuration (`src/main/resources/application.yml`)

```yaml
spring:
  config:
    import: optional:file:../.env[.properties]   # reuse the Docker .env, no second copy of the password
  neo4j:
    uri: ${NEO4J_URI:bolt://localhost:7687}
    authentication:
      username: ${NEO4J_USERNAME:neo4j}
      password: ${NEO4J_PASSWORD}
```

What Spring Boot auto-configures from this:

```mermaid
graph LR
    P[spring.neo4j.*] --> D[org.neo4j.driver.Driver<br/>connection pool]
    D --> C[Neo4jClient]
    D --> TM[Neo4jTransactionManager]
    C --> T[Neo4jTemplate]
    T --> R[Neo4jRepository proxies]
    TM --> TX["@Transactional"]
```

The `Driver` is thread-safe and expensive to build: one per application. Sessions are cheap and are opened per unit of work. Spring manages them for you.

## 4. Build and run

```powershell
cd spring-boot-project
mvn clean package -DskipTests
mvn spring-boot:run
# or: java -jar target\customer-relationship-graph-service-1.0.0.jar
```

The app must be started **from `spring-boot-project`**, because `../.env` is resolved relative to the working directory. From elsewhere, set `$env:NEO4J_PASSWORD` instead.

Expected log lines:

```
Neo4j schema verified: 9 constraints/indexes
Tomcat started on port 8080 (http) with context path '/'
Started CustomerGraphApplication in 3.1 seconds
```

`SchemaInitializer` creates the constraints and indexes idempotently on every start.

## 5. Verify

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health | ConvertTo-Json -Depth 5
```

Expected (abridged):

```json
{ "status": "UP", "components": { "neo4j": { "status": "UP", "details": { "edition": "community", "server": "5.26.x@localhost:7687", "database": "neo4j" } } } }
```

Open Swagger UI at <http://localhost:8080/swagger-ui.html>.

## Troubleshooting

| Error | Fix |
|---|---|
| `The client is unauthorized due to authentication failure` | The password in `.env` differs from the one the database was created with (see the Lab 01 troubleshooting table) |
| `ServiceUnavailableException: Could not perform discovery` / `Connection refused` | Neo4j is not running: `docker compose ps` |
| Literal `${NEO4J_PASSWORD}` in the error | The app did not find `../.env`. Start it from `spring-boot-project`, or set the environment variable |
| `release version 21 not supported` | Maven runs on an older JDK: set `JAVA_HOME` (step 1) |

## Checkpoint

- [ ] `/actuator/health` shows Neo4j `UP`
- [ ] You can name the beans Boot creates from `spring.neo4j.*`
