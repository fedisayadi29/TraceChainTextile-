# syntax=docker/dockerfile:1
# Image du passport-service. Contexte de build : racine du dépôt (pom parent + contracts/).
#   docker build -f passport-service/Dockerfile -t tracechain/passport-service .

# ---------- Étape 1 : compilation (JDK + Maven) ----------
FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY contracts ./contracts
COPY passport-service/pom.xml passport-service/
COPY passport-service/src passport-service/src
# Les tests s'exécutent en CI (ils lancent un PostgreSQL embarqué) ; ici on ne fait que packager.
# Le cache Maven est conservé entre deux builds (BuildKit).
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -f passport-service/pom.xml package -DskipTests

# ---------- Étape 2 : exécution (JRE seul, Alpine) ----------
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S tracechain && adduser -S -G tracechain -H -s /sbin/nologin tracechain
WORKDIR /app
COPY --from=build --chown=tracechain:tracechain /workspace/passport-service/target/passport-service.jar app.jar
USER tracechain
EXPOSE 8081
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=12 \
    CMD wget -qO- http://localhost:8081/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
