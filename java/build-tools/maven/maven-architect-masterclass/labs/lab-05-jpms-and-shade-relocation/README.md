# Lab 05: JPMS (Java Platform Module System) & Shade Relocation

## Architectural Objectives
1. **Strong Encapsulation with JPMS (`module-info.java`):** Compile and package a modular JAR exposing only `com.architect.jpms.api` while encapsulating `com.architect.jpms.internal`.
2. **Safe Fat-JAR Packaging (`maven-shade-plugin`):** Relocate shaded packages (`<relocation>`) to eliminate classpath collisions and merge SPI descriptors via `ServicesResourceTransformer`.

## Exercises
1. Build the modular reactor:
   ```bash
   mvn clean package
   ```
2. Inspect the generated module descriptor:
   ```bash
   javap --describe-module -p domain-module/target/domain-module-1.0.0.jar
   ```
3. Inspect the shaded JAR contents to verify package relocation (`com.architect.shaded.slf4j`):
   ```bash
   jar tf shaded-agent/target/shaded-agent-1.0.0.jar | grep shaded
   ```
