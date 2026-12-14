# Apache Maven Solution Architect Labs & Documentation

A hands-on enterprise reference suite designed for **Senior Java Developers** and **Java Solution Architects**.

## Repository Structure

```text
maven-architect-masterclass/
├── README.md                                      # Master index & execution instructions
├── docs/
│   └── MAVEN_ARCHITECT_GUIDE.md                   # Deep-dive architectural reference notes
└── labs/
    ├── lab-01-enterprise-bom-and-parent/          # Corporate Parent, Platform BOM & Reactor decoupling
    │   ├── pom.xml                                # Root Reactor Aggregator (CI-friendly ${revision})
    │   ├── corporate-parent/pom.xml               # Standardized plugins, Enforcer & Reproducible Builds
    │   ├── platform-bom/pom.xml                   # Centralized dependencyManagement BOM
    │   ├── service-api/                           # Clean API module
    │   └── service-core/                          # Consumer importing BOM + Flatten Plugin
    ├── lab-02-enforcer-and-supply-chain/          # Architectural fitness functions & CycloneDX SBOM
    │   ├── pom.xml                                # Strict convergence, banned deps, reproducible timestamps
    │   └── src/main/java/com/architect/supplychain/App.java
    ├── lab-03-build-performance-and-cache/        # .mvn/ tuning, Build Cache Extension & Jib
    │   ├── .mvn/
    │   │   ├── jvm.config                         # G1GC & TieredStopAtLevel=1 compiler flags
    │   │   ├── maven.config                       # Parallel reactor (-T1C) & batch flags
    │   │   ├── extensions.xml                     # Apache Maven Build Cache Extension
    │   │   └── maven-build-cache-config.xml       # Input hashing & remote cache policy
    │   ├── pom.xml
    │   └── src/main/java/com/architect/perf/FastService.java
    ├── lab-04-custom-mojo-and-extension/          # Custom Maven Plugin (JSR-330) + Lifecycle Extension
    │   ├── pom.xml
    │   ├── architecture-enforcer-plugin/          # Custom Mojo scanning bytecode/dependencies
    │   └── build-telemetry-extension/             # AbstractMavenLifecycleParticipant hook
    └── lab-05-jpms-and-shade-relocation/          # Java Platform Module System & Shade Transformers
        ├── pom.xml
        ├── domain-module/                         # JPMS module-info.java with service exports
        └── shaded-agent/                          # Shade relocation + ServicesResourceTransformer
```

## Prerequisites
* **JDK:** 17 or 21 LTS (`java -version`)
* **Maven:** 3.9.6+ or 3.10.x (`mvn -version`)

## Quick Execution Guide
Each lab is self-contained and can be built independently:
```bash
cd labs/lab-01-enterprise-bom-and-parent
mvn clean verify -Drevision=1.0.0-RC1
```
