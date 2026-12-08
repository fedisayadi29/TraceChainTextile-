# syntax=docker/dockerfile:1
# Image du trace-service. Contexte de build : racine du dépôt (pom parent + contracts/).
#   docker build -f trace-service/Dockerfile -t tracechain/trace-service .

# ---------- Étape 1 : compilation (JDK + Maven) ----------
FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY contracts ./contracts
COPY trace-service/pom.xml trace-service/
COPY trace-service/src trace-service/src
# Les tests s'exécutent en CI (ils lancent un PostgreSQL embarqué) ; ici on ne fait que packager.
# Le cache Maven est conservé entre deux builds (BuildKit).
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -f trace-service/pom.xml package -DskipTests

# ---------- Étape 2 : exécution (JRE seul, Alpine) ----------
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S tracechain && adduser -S -G tracechain -H -s /sbin/nologin tracechain
WORKDIR /app
COPY --from=build --chown=tracechain:tracechain /workspace/trace-service/target/trace-service.jar app.jar
USER tracechain
# 9090 : gRPC ; 8082 : Actuator HTTP
EXPOSE 9090 8082
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=12 \
    CMD wget -qO- http://localhost:8082/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
