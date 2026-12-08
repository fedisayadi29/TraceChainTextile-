# Docker, cloud-native, sécurité, traçage et intégration continue

## Conteneurs et orchestration

Chaque service a un Dockerfile **multi-stage** : une étape `maven:3-eclipse-temurin-21` compile,
l'image finale `eclipse-temurin:21-jre-alpine` ne contient que le JRE et le jar (le frontend :
`node:24-alpine` puis `nginx-unprivileged`). Les cinq images tournent sous un utilisateur
**non-root** (`id` dans les conteneurs : uid 100 pour les services Java, uid 101 pour nginx) et
déclarent un healthcheck. D'après `docker history`, une image Java pèse environ 305 Mo
décompressés, dont 218 Mo pour Alpine, ses paquets et le JRE ; le frontend pèse 82 Mo.

`docker-compose.yml` assemble par `include:` les deux fichiers des parties A et B : réseau dédié
`tracechain-net`, trois volumes nommés (deux PostgreSQL et le fichier H2), un healthcheck par
service (`pg_isready`, `/actuator/health`, `docker-healthcheck` pour Zipkin), un ordre de
démarrage par `depends_on: condition: service_healthy` et `restart: unless-stopped`. Sur une
copie propre du dépôt où seul `.env` a été créé, **une seule commande** suffit :

```
docker compose up --build -d   -> code 0
8/8 conteneurs healthy en 70 s (images en cache)
premier build complet (aucune image) : 278 s pour la seule commande
```

## Cloud-native

Toute la configuration passe par des variables d'environnement (`.env`, à partir de
`.env.example` commité ; `.env` est ignoré par Git). Aucun secret n'est écrit dans le code ni
dans les tests : ceux-ci génèrent leurs mots de passe et clés à l'exécution. Les services sont
sans état (l'état vit dans les bases), écrivent leurs logs sur la sortie standard et exposent
Actuator (`health`, `info`, `prometheus`).

## Sécurité JWT sur la gateway

La gateway (Spring Cloud Gateway 5.0.5, WebFlux) délivre sur `POST /auth/token` un jeton HS256
signé par `JWT_SECRET`, après vérification d'un mot de passe haché en bcrypt. Deux rôles :
MANUFACTURER (lecture et écriture) et AUDITOR (lecture et intégrité). Les refus sont des
ProblemDetail JSON : 401 sans jeton ou avec un jeton forgé ou expiré, 403 pour un auditeur qui
écrit. La route du passeport public est la seule ouverte sans jeton.

## Traçage distribué

Les quatre services Java utilisent Micrometer Tracing avec le pont OpenTelemetry et exportent
leurs spans vers Zipkin. Le contexte W3C (`traceparent`) traverse la gateway, le
passport-service, l'appel gRPC et l'appel SOAP : Spring Web Services n'étant pas instrumenté, le
passport-service crée lui-même un span « soap VerifyCertificate » et injecte l'en-tête par un
intercepteur. Chaque ligne de log porte `[service,traceId,spanId]`. Mesure réelle (smoke-test) :
la trace `090e14939e2825d81332715e61804519` compte 11 spans répartis sur api-gateway,
passport-service, compliance-service et trace-service.

## Intégration continue

`.github/workflows/ci.yml` exécute, à chaque push et pull request, quatre jobs : `mvn verify` de
tous les modules (avec cache Maven ; les tests Testcontainers y disposent de Docker), le lint, les
tests et le build du frontend, `docker compose config`, puis la construction des cinq images en
matrice (taille affichée, échec si l'utilisateur est root). Limite honnête : le workflow n'a pas
encore tourné, faute de dépôt distant au moment de la rédaction.
