# Lab 12: Testing with Testcontainers

**Goal:** run fast unit tests without a database, and integration tests against a real, disposable Neo4j in Docker. Also: validate every Cypher file in the repository automatically.
**Time:** 60 minutes. **Prerequisite:** Docker Desktop running.

## Test pyramid in this project

| Test | Type | Spring context | Neo4j | Runs in |
|---|---|---|---|---|
| `CustomerServiceTest`, `CustomerGraphServiceTest` | Unit (Mockito) | none | none | `mvn test` |
| `CustomerControllerTest` | Web slice `@WebMvcTest` | MVC only | none (mocked services) | `mvn test` |
| `CustomerRepositoryIT` | Repository slice `@DataNeo4jTest` | Neo4j only | Testcontainers | `mvn verify` |
| `CustomerApiIT` | Full stack `@SpringBootTest(RANDOM_PORT)` | full | Testcontainers | `mvn verify` |
| `UseCaseQueryServiceIT` | Use-case queries + expected outputs | full | Testcontainers | `mvn verify` |
| `CypherScriptsIT` | Executes **every** `.cypher` file in `scripts/`, `labs/`, `use-cases/` | none | Testcontainers | `mvn verify` |

Surefire runs `*Test` classes during `test`. Failsafe runs `*IT` classes during `verify`.

## The Testcontainers wiring

```java
@TestConfiguration(proxyBeanMethods = false)
public class TestNeo4jConfiguration {
    @Bean
    @ServiceConnection                     // Spring Boot 3.1+: sets spring.neo4j.uri/auth from the container
    Neo4jContainer<?> neo4jContainer() {
        return new Neo4jContainer<>("neo4j:5.26-community");
    }
}

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(TestNeo4jConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)   // skipped (not failed) when Docker is not running
class CustomerApiIT { ... }
```

- **The container is a Spring bean.** Spring caches the test context, so all test classes with the same configuration share **one** container.
- Use the **same image tag** as `docker-compose.yml`, so tests run against what you develop against.
- Each test calls `CypherScripts.loadSeedData(driver)` in `@BeforeEach`: wipe, then load `scripts/02-seed-data.cypher`. Tests use the same dataset as the docs, so the documented expected outputs are *asserted*.

## Run

```powershell
cd spring-boot-project
mvn test                                    # unit and web tests only, no Docker needed (~20 s)
mvn verify                                  # everything, including Testcontainers (~3-4 min first run, pulls the image)
mvn verify "-Dit.test=CypherScriptsIT"      # validate all Cypher files only
```

Expected summary of `mvn verify` (verified, about 6 minutes on Docker Desktop):

```
[INFO] Tests run: 13, Failures: 0, Errors: 0, Skipped: 0      <- surefire (unit and web)
[INFO] Tests run: 23, ... -- in com.learning.neo4j.crm.CypherScriptsIT     <- one per .cypher file
[INFO] Tests run: 5,  ... -- in ...repository.CustomerRepositoryIT
[INFO] Tests run: 5,  ... -- in ...usecases.UseCaseQueryServiceIT
[INFO] Tests run: 9,  ... -- in ...web.CustomerApiIT
[INFO] Tests run: 42, Failures: 0, Errors: 0, Skipped: 0      <- failsafe (integration)
[INFO] BUILD SUCCESS
```

You will see INFO notifications like `CartesianProduct` from `CustomerRepository.linkFriends`. They are expected: matching two unrelated nodes by id is a 1x1 cartesian product.

## Cypher validation as a test

`CypherScriptsIT` creates one `DynamicTest` per `.cypher` file. For each file it drops all data, constraints and indexes, then runs the file statement by statement. A typo in a lab, or a query that only worked because of leftover state, fails the build. This is how this repository keeps "all Cypher examples executable" true over time.

## Troubleshooting

| Problem | Fix |
|---|---|
| ITs report `Skipped` | Docker is not running, or Testcontainers cannot find it. Start Docker Desktop |
| `Could not find a valid Docker environment` | Restart Docker Desktop, check that `docker info` works in the same terminal, then rerun |
| Slow first run | Image pull (~600 MB). Later runs reuse it |
| `Mockito is currently self-attaching` warning | Harmless on JDK 21 |

## Exercise

Write `ProductRepositoryIT` that saves two products in the same new category through `ProductService` and asserts that only **one** `Category` node exists. Hint: `CustomerApiIT.createProductCreatesCategoryOnce` does it over HTTP.

## Checkpoint

- [ ] `mvn verify` is green locally
- [ ] You can explain `@ServiceConnection` and context caching
