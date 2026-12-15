# Build stage
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN apk add --no-cache maven && mvn clean package -DskipTests -q

# Runtime stage
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S medexa && adduser -S medexa -G medexa
COPY --from=builder /app/target/*.jar app.jar
RUN mkdir -p /app/uploads
COPY seed-uploads /app/uploads
RUN chown -R medexa:medexa /app
USER medexa

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD sh -c "wget -qO- http://localhost:${PORT:-${SERVER_PORT:-8080}}/actuator/health || exit 1"

ENTRYPOINT ["sh", "-c", "exec java -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom -Dserver.port=${PORT:-${SERVER_PORT:-8080}} -jar app.jar"]
