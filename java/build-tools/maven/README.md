# Enterprise Apache Maven: Solution Architect's Reference Guide

> **Target Audience:** Senior Java Engineers & Java Solution Architects  
> **Baseline Ecosystem:** Apache Maven 3.9.x / 3.10.x (Production GA) & Maven 4.0.0-rc (Next-Gen Architecture), JDK 17/21 LTS  

---

## 1. Architectural Internals & Build Lifecycle Mechanics

### 1.1 Reactor Execution & Topological Sorting
In multi-module builds, Maven constructs a **Directed Acyclic Graph (DAG)** of modules using the Reactor (`org.apache.maven.execution.ProjectDependencyGraph`).
* **Dependency Edges:** Determined by `<parent>`, `<dependencies>`, `<plugin><dependencies>`, and `<extensions>`.
* **Parallel Builds (`-T`):**
  * `-T 4`: Fixed thread pool of 4 threads.
  * `-T 1C`: 1 thread per available CPU core (recommended for CI agents).
  * **Thread-Safety Contract:** Plugins lacking `@Mojo(threadSafe = true)` emit warnings and risk race conditions on shared state or non-isolated target directories.
* **Smart Reactor Flags:**
  * `-pl :module-a,:module-b` (Project List): Target specific modules.
  * `-am` (`--also-make`): Build upstream dependencies required by `-pl`.
  * `-amd` (`--also-make-dependents`): Build downstream consumers affected by changes in `-pl` (critical for PR validation pipelines).
  * `-rf :module-b` (`--resume-from`): Resume an interrupted reactor build from the failed node.

### 1.2 Classloader Hierarchy (Plexus ClassWorlds)
Understanding Maven's isolated classloader tree prevents `LinkageError`, `NoSuchMethodError`, and plugin classpath pollution:
1. **Bootstrap ClassLoader:** JDK core classes (`java.*`).
2. **System ClassLoader:** `plexus-classworlds-*.jar` boot launcher.
3. **Core ClassLoader (`plexus.core`):** Maven core libraries (`maven-core`, `maven-model`, `maven-resolver`, SLF4J).
4. **Core Extensions ClassLoader:** Loaded via `.mvn/extensions.xml` (e.g., Maven Build Cache Extension, Tycho, Takari Smart Builder). Shares visibility with `plexus.core`.
5. **Project / Plugin Realm (`plugin.groupId:artifactId:version`):** Isolated per plugin! Plugins cannot see project `<dependencies>` unless explicitly configured, and project code cannot see plugin dependencies.

### 1.3 Maven 3.9/3.10 Resolver Transport & Locking
* **Native HTTP Transport:** Replaced legacy Wagon in 3.9+, offering HTTP/2 support, connection pooling, and faster parallel artifact downloads (`-Daether.connector.basic.threads=8`).
* **Split Local Repository:** Separates locally installed artifacts from remote-cached artifacts (`-Dmaven.repo.local.tail=...` or `-Daether.enhancedLocalRepository.split=true`), enabling safe Docker layer caching and CI cache invalidation.
* **Named Locks (`-Daether.syncContext.named.factory=file-lock` / `redisson`):** Prevents concurrent Maven processes on shared CI runners from corrupting `~/.m2/repository`.

---

## 2. Multi-Module Governance & Bill of Materials (BOM)

### 2.1 Structural Separation: Corporate Parent vs. Aggregator vs. BOM
A classic anti-pattern is conflating the **Corporate Parent POM** with the **Reactor Aggregator POM**.

| POM Role | `<packaging>` | Purpose | Versioning Cadence |
| :--- | :--- | :--- | :--- |
| **Corporate Parent POM** | `pom` | Standardizes compiler flags, plugin versions (`<pluginManagement>`), Enforcer rules, distributionManagement, and organizational metadata. | Slow (Quarterly / Per JDK LTS) |
| **Platform BOM** | `pom` | Defines `<dependencyManagement>` strictly for transitive/aligned library versions. Imported via `<scope>import</scope>`. | Moderate (Per platform release) |
| **Reactor Aggregator** | `pom` | Lists `<modules>` for a single Git repository to orchestrate reactor builds. Often has **no** `<parent>` link from child modules if multi-repo. | Fast (Every commit / CI-friendly `${revision}`) |

### 2.2 Transitive Dependency Resolution Algorithm
Maven uses **Nearest-Definition Wins** (shortest path in the dependency tree; ties broken by declaration order in POM)—**not** "Highest Version Wins" (unlike Gradle).
* **Architectural Risk:** A direct dependency to an old utility library (depth 1) will silently downgrade a transitive dependency required by a core framework (depth 2), causing runtime `NoSuchMethodError`.
* **Mitigation:**
  1. Centralize all versions in `<dependencyManagement>` (which overrides transitive versions regardless of depth).
  2. Enforce strict convergence with `maven-enforcer-plugin` (`dependencyConvergence` and `banDuplicateClasses`).

### 2.3 CI-Friendly Versioning (`${revision}`)
Hardcoding `<version>1.2.3-SNAPSHOT</version>` across 50 POMs causes merge conflicts and noisy Git diffs.
* Use `${revision}`, `${sha1}`, and `${changelist}` in `<version>`.
* **Mandatory Requirement:** Pair with `flatten-maven-plugin` (`flatten:flatten`) during `process-resources` so deployed/installed POMs resolve `${revision}` to a concrete literal version; otherwise downstream consumers fail to resolve the artifact.

---

## 3. Dependency & Supply-Chain Governance

### 3.1 `maven-enforcer-plugin` Architectural Guardrails
Enforcer rules act as automated architectural fitness functions at build time:
* `requireMavenVersion` & `requireJavaVersion`: Prevent "works on my machine" drift.
* `dependencyConvergence`: Fails build if any two paths in the dependency graph resolve to different versions of the same GAV.
* `banTransitiveDependencies` / `bannedDependencies`: Block legacy logging bridges (`commons-logging`, `log4j:log4j`), `junit:junit` (enforce JUnit 5), or sun.misc internal APIs.
* `requireUpperBoundDeps`: Ensures resolved versions are never lower than any requested transitive constraint.

### 3.2 Software Bill of Materials (SBOM) & Reproducible Builds
* **Reproducible Builds:** Set `<project.build.outputTimestamp>` (ISO-8601 timestamp). Maven plugins (`maven-jar-plugin`, `maven-compiler-plugin`, `maven-shade-plugin`) strip non-deterministic timestamps and normalize ZIP entry ordering/permissions so identical source produces bit-for-bit identical SHA-256 checksums.
* **CycloneDX SBOM Generation:** Bind `cyclonedx-maven-plugin` (`makeAggregateBom`) to the `package` or `verify` phase to emit `bom.json` / `bom.xml` for vulnerability scanning (Trivy, Grype, Dependency-Track).

---

## 4. Build Performance Engineering & Caching

### 4.1 `.mvn/` Directory Architecture
Commit a `.mvn/` directory at the repository root to standardize build flags across all developers and CI pipelines:
* `.mvn/jvm.config`: JVM tuning flags (`-Xms1g -Xmx4g -XX:+UseG1GC -XX:+TieredCompilation -XX:TieredStopAtLevel=1` for fast compilation).
* `.mvn/maven.config`: Default CLI arguments (one per line in Maven 3.9+, e.g., `-T1C`, `--batch-mode`, `-DtrimStackTrace=false`).
* `.mvn/extensions.xml`: Core build extensions (e.g., `maven-build-cache-extension`).

### 4.2 Apache Maven Build Cache Extension
Unlike incremental compilation alone, `maven-build-cache-extension` hashes inputs (source files, effective POM, plugin parameters, dependency checksums) into a deterministic build key:
* **Local & Remote Cache:** Stores packaged JARs, test reports, and generated sources in `~/.m2/build-cache` and pushes to a remote HTTP/WebDAV/S3 cache from CI.
* **Cache Hit:** Skips `compile`, `test`, `package` phases for unchanged modules in a monorepo, restoring outputs directly into `target/`.

---

## 5. Custom Plugin (Mojo) & Core Extension Engineering

### 5.1 Mojo Architecture (`maven-plugin-api`)
* **JSR-330 (`javax.inject` / `jakarta.inject`) + Maven Plugin Annotations:** Modern Mojos use `@Mojo(name = "...", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)` and `@Parameter(property = "...", defaultValue = "...")`.
* **Dependency Resolution in Mojos:** Never instantiate legacy `RepositorySystem` manually; inject `org.eclipse.aether.RepositorySystem` and `MavenProject` / `MavenSession` via `@Inject` or `@Parameter(defaultValue = "${session}", readonly = true)`.
* **Testing Mojos:** Use `maven-verifier` or `takari-plugin-testing` for real integration tests (`invoker` / `maven-invoker-plugin`) rather than brittle mock-only unit tests.

### 5.2 Core Lifecycle Extensions (`AbstractMavenLifecycleParticipant`)
Extensions hook into `afterProjectsRead(MavenSession)` and `afterSessionEnd(MavenSession)` **before** any lifecycle phase begins. Use cases:
* Dynamically injecting dependencies, properties, or repositories across all reactor modules based on Git branch or environment metadata.
* Enforcing custom corporate telemetry or build-time compliance checks across all builds without requiring POM edits.

---

## 6. JPMS (Java Platform Module System) & Packaging Strategies

### 6.1 JPMS Multi-Module Builds
* Place `module-info.java` in `src/main/java`.
* Maven Compiler Plugin 3.11+ automatically places dependencies with `module-info.class` or `Automatic-Module-Name` on `--module-path` and legacy JARs on `--class-path`.
* **Test Execution Caveat:** Surefire patches the main module (`--patch-module`) when `src/test/java` lacks a `module-info.java` (whitebox testing) or runs on module path when `src/test/java/module-info.java` exists (blackbox testing).

### 6.2 Fat JARs vs. Layered Containers
* **Maven Shade Plugin:** Merges classes and transforms overlapping metadata (`ServicesResourceTransformer` for `META-INF/services/*`, `AppendingTransformer` for `spring.handlers` / `reference.conf`). Always relocate (`<relocation>`) shaded internal libraries to avoid classpath collisions.
* **Jib (`jib-maven-plugin`):** Builds deterministic, daemonless OCI container images directly from Maven without a `Dockerfile`, separating dependencies, resources, and classes into distinct image layers for sub-second container rebuilds.

---

## 7. Maven 4 Architectural Evolution (Forward Compatibility)
* **Build POM vs. Consumer POM:** Maven 4 separates the developer-facing `pom.xml` (Model 4.1.0, supporting `<subprojects>`, automatic parent version inference, and CI-friendly variables natively) from the published **Consumer POM** (Model 4.0.0), which strips build-only plugins, test dependencies, and internal hierarchy before publishing to Maven Central / Artifactory.
* **Lifecycle Tree & `before:` / `after:` Phases:** Replaces the rigid linear phase list with a directed execution tree supporting dynamic `before:test` / `after:package` hooks.
* **Migration Readiness:** Run `mvnup check` (from Maven 4 distribution) against existing Maven 3.9/3.10 repositories to audit deprecated plugin configurations and POM incompatibilities.
