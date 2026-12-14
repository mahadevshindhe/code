# Lab 03: Build Performance Engineering (.mvn/ & Build Cache Extension)

## Architectural Objectives
1. **Repository-Scoped JVM & CLI Tuning (`.mvn/`):** Automatically apply `-T1C`, batch mode, and C1-only JIT (`-XX:TieredStopAtLevel=1`) for short-lived build processes.
2. **Apache Maven Build Cache Extension:** Hash module inputs (sources, POM, plugin configurations) to skip redundant compilation and testing across incremental builds.

## Exercises
1. Run an initial cold build:
   ```bash
   mvn clean verify
   ```
2. Run a second build without changing any source files:
   ```bash
   mvn verify
   ```
   Observe `[INFO] Found cached build, restoring ... from cache` in the build output.
3. Modify `FastService.java` and re-run `mvn verify` to observe automatic cache invalidation.
