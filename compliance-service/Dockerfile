# syntax=docker/dockerfile:1
# Image du compliance-service. Contexte de build : racine du dépôt (pom parent + contracts/).
#   docker build -f compliance-service/Dockerfile -t tracechain/compliance-service .

# ---------- Étape 1 : compilation (JDK + Maven) ----------
FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY contracts ./contracts
COPY compliance-service/pom.xml compliance-service/
COPY compliance-service/src compliance-service/src
# Classes JAXB générées ici depuis contracts/soap/compliance.xsd ; tests exécutés en CI.
# Le cache Maven est conservé entre deux builds (BuildKit).
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -f compliance-service/pom.xml package -DskipTests

# ---------- Étape 2 : exécution (JRE seul, Alpine) ----------
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S tracechain && adduser -S -G tracechain -H -s /sbin/nologin tracechain \
    # Base H2 fichier : un volume nommé neuf reprend le propriétaire de ce dossier
    && mkdir /data && chown tracechain:tracechain /data
WORKDIR /app
COPY --from=build --chown=tracechain:tracechain /workspace/compliance-service/target/compliance-service.jar app.jar
USER tracechain
VOLUME /data
EXPOSE 8083
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=12 \
    CMD wget -qO- http://localhost:8083/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
