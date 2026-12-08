# syntax=docker/dockerfile:1
# Image de l'api-gateway. Contexte de build : racine du dépôt (pom parent).
#   docker build -f api-gateway/Dockerfile -t tracechain/api-gateway .

# ---------- Étape 1 : compilation (JDK + Maven) ----------
FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY api-gateway/pom.xml api-gateway/
COPY api-gateway/src api-gateway/src
# Les tests s'exécutent en CI ; ici on ne fait que packager. Cache Maven conservé (BuildKit).
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -f api-gateway/pom.xml package -DskipTests

# ---------- Étape 2 : exécution (JRE seul, Alpine) ----------
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S tracechain && adduser -S -G tracechain -H -s /sbin/nologin tracechain
WORKDIR /app
COPY --from=build --chown=tracechain:tracechain /workspace/api-gateway/target/api-gateway.jar app.jar
USER tracechain
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=12 \
    CMD wget -qO- http://localhost:8080/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
