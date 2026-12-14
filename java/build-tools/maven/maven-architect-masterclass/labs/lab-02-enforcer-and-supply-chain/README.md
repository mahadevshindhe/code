# Lab 02: Enforcer Guardrails, Reproducible Builds & CycloneDX SBOM

## Architectural Objectives
1. **Dependency Convergence (`dependencyConvergence`):** Fail the build immediately if transitive paths resolve conflicting versions of any dependency.
2. **Banned Legacy Dependencies:** Block `commons-logging`, legacy `log4j:log4j`, and `junit:junit` (JUnit 4).
3. **Bit-for-Bit Reproducible Builds:** Verify that two clean builds produce the exact same SHA-256 artifact digest.
4. **SBOM Generation:** Generate a CycloneDX `bom.json` during the `package` phase.

## Exercises
1. Build twice and verify identical checksums:
   ```bash
   mvn clean package && sha256sum target/supply-chain-service-1.0.0.jar > build1.sha256
   mvn clean package && sha256sum target/supply-chain-service-1.0.0.jar > build2.sha256
   diff build1.sha256 build2.sha256
   ```
2. Inspect the generated CycloneDX SBOM at `target/bom.json`.
3. Uncomment the banned `commons-logging` dependency in `pom.xml` and run `mvn validate` to observe the Enforcer failure.
