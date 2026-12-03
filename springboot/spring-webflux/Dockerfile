# syntax=docker/dockerfile:1

# ---- Build: compile with the Maven wrapper, then split the jar into layers ----
FROM eclipse-temurin:26-jdk-alpine AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# Dependencies in their own layer: re-downloaded only when pom.xml changes
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src/ src/
# Tests run in CI (./mvnw verify), not in the image build: the ITs need Docker
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/reactive-commerce-platform-*.jar extract --layers --launcher --destination /layers

# ---- Runtime: JRE only, non-root, layers ordered from least to most often changed ----
FROM eclipse-temurin:26-jre-alpine
RUN addgroup -S app && adduser -S -G app -H app
WORKDIR /app
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
USER app
EXPOSE 8080
# Size the heap from the container's memory limit; crash fast (and get restarted) on OOM instead of limping
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health/readiness || exit 1
# Exec form: java is PID 1 and receives SIGTERM directly, so graceful shutdown runs
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
