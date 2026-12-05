# Multi-stage non-root Dockerfile for Hazri Spring Boot server (§9, §13)
FROM eclipse-temurin:21-jdk-jammy AS builder
WORKDIR /workspace

COPY mvnw mvnw.cmd pom.xml ./
COPY .mvn .mvn
COPY hazri-core/pom.xml hazri-core/pom.xml
COPY hazri-server/pom.xml hazri-server/pom.xml
COPY hazri-core/src hazri-core/src
COPY hazri-server/src hazri-server/src

RUN chmod +x mvnw && ./mvnw -B -pl hazri-server -am package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN groupadd --system hazri && useradd --system --gid hazri --create-home hazri \
    && apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=builder --chown=hazri:hazri /workspace/hazri-server/target/hazri-server-*.jar /app/app.jar

USER hazri
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD curl -fsS http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:+UseG1GC", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
