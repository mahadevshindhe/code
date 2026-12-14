# Lab 04: Custom Maven Plugin (Mojo) & Core Lifecycle Extension

## Architectural Objectives
1. **Custom Thread-Safe Mojo (`architecture-enforcer-plugin`):** Implement a custom Maven plugin using JSR-330 (`@Inject`) and `maven-plugin-annotations` that inspects `MavenProject` dependencies and enforces architectural policies (e.g., forbidding SNAPSHOT dependencies in release builds or enforcing package naming rules).
2. **Core Lifecycle Extension (`build-telemetry-extension`):** Implement `AbstractMavenLifecycleParticipant` to intercept the Maven Reactor before any lifecycle phase starts (`afterProjectsRead`) and after completion (`afterSessionEnd`).

## Exercises
1. Build and install both the plugin and extension into your local repository:
   ```bash
   mvn clean install
   ```
2. Wire `architecture-enforcer-plugin` into any project's `verify` phase or invoke directly:
   ```bash
   mvn com.architect.tooling:architecture-enforcer-plugin:1.0.0:audit-architecture
   ```
3. Register `build-telemetry-extension` in a target project's `.mvn/extensions.xml` to observe reactor-wide telemetry hooks.
