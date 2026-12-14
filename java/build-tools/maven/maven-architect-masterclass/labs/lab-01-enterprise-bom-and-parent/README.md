# Lab 01: Corporate Parent, Platform BOM & CI-Friendly Versioning

## Architectural Objectives
1. **Decouple Reactor Aggregation from Inheritance:** The root `pom.xml` aggregates modules (`<modules>`) without forcing modules to inherit aggregator-only plugins.
2. **Platform BOM (`<scope>import</scope>`):** Centralize dependency versions in `platform-bom` so microservices import a single version coordinate.
3. **CI-Friendly Versioning (`${revision}`):** Eliminate version churn across POMs while using `flatten-maven-plugin` to ensure published POMs contain resolved literal versions.

## Exercises
1. Run `mvn validate` and inspect `service-core/.flattened-pom.xml` after running `mvn process-resources`.
2. Override the build version dynamically without modifying any file:
   ```bash
   mvn clean verify -Drevision=2.4.0-RELEASE
   ```
3. Inspect the effective POM of `service-core`:
   ```bash
   mvn help:effective-pom -pl :service-core -Drevision=2.4.0-RELEASE
   ```
