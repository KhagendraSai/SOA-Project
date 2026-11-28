# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
# Download dependencies first so they are cached between source changes
COPY pom.xml .
RUN mvn -B -q dependency:go-offline || true
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system edupulse \
    && useradd --system --gid edupulse --home /app edupulse
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
USER edupulse

ENV SERVER_PORT=8083 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8083

HEALTHCHECK --interval=15s --timeout=5s --start-period=90s --retries=5 \
    CMD curl -fs http://localhost:${SERVER_PORT}/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
