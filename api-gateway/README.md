# api-gateway (Spring Cloud Gateway, JWT) : partie B, Arij Nasr

Point d'entrée unique de TraceChain Textile, sans état et sans base : émission et validation
de jetons JWT HS256, contrôle d'accès par rôle, CORS, routage vers le passport-service,
corrélation des requêtes.

| Élément | Valeur |
|---------|--------|
| Pile | Java 21, Spring Boot 4.1.2, Spring Cloud 2025.1.5 (`spring-cloud-starter-gateway-server-webflux`, Gateway 5.0.5), Spring Security 7 (resource server JWT, Nimbus) |
| Port | 8080 (publié sur l'hôte par `GATEWAY_PORT`) |
| État | aucun : pas de session, pas de cache de requête, pas de base |

## Routes et contrôle d'accès

| Requête | Accès | Destination |
|---------|-------|-------------|
| `POST /auth/token` | public | traité par la gateway |
| `GET /public/passport/{lotCode}` | public | passport-service `/api/v1/public/passport/{lotCode}` (réécriture) |
| `GET /api/v1/public/**` | public | passport-service |
| `GET` / `HEAD /api/v1/**` (dont `/lots/{id}/integrity`) | `MANUFACTURER` ou `AUDITOR` | passport-service |
| `POST` / `PUT` / `PATCH` / `DELETE /api/v1/**` | `MANUFACTURER` | passport-service |
| `GET /actuator/health/**`, `/actuator/info` | public | gateway |
| `GET /actuator/prometheus` | `MANUFACTURER` ou `AUDITOR` | gateway |
| tout le reste | refusé | — |

Les règles sont regroupées dans `AccessPolicy` (testées unitairement) et appliquées par
`RoleAuthorizationManager`. Sans jeton valide : **401** ; avec un jeton valide mais un rôle
insuffisant : **403**. Les deux sont en `application/problem+json` ; le 401 porte l'en-tête
`WWW-Authenticate: Bearer` (avec `error="invalid_token"` si un jeton invalide ou expiré a été
présenté).

## Jetons

```
POST /auth/token   {"username": "fabricant", "password": "..."}
200 {"accessToken": "eyJ...", "tokenType": "Bearer", "expiresIn": 3600, "roles": ["MANUFACTURER"]}
401 identifiants incorrects (ProblemDetail, sans dire si l'identifiant existe)
400 corps incomplet (ProblemDetail)
```

- Signature HS256 avec `JWT_SECRET` (base64, 32 octets minimum une fois décodé ; refus au
  démarrage sinon).
- Revendications : `iss=tracechain-gateway`, `sub`, `roles`, `iat`, `exp`. À la validation :
  signature, émetteur, présence et validité de `exp` (tolérance d'horloge 5 s).
- Comptes de démonstration définis par variables d'environnement, avec mots de passe hachés
  en bcrypt. Un identifiant inconnu déclenche aussi une comparaison bcrypt (temps de réponse
  identique).

## Traçage et corrélation

- `X-Request-Id` : repris s'il est fourni et bien formé, sinon généré ; transmis au service
  amont et renvoyé au client ; chaque requête est journalisée (méthode, chemin, statut,
  durée, identifiant).
- En-têtes W3C `traceparent` / `tracestate` : transmis tels quels au service amont (vérifié par
  test). Micrometer Tracing + OpenTelemetry (phase 9) y ajoutera le span de la gateway.

## Configuration (variables d'environnement uniquement)

| Variable | Rôle | Défaut |
|----------|------|--------|
| `PASSPORT_SERVICE_URI` | adresse du passport-service | obligatoire |
| `JWT_SECRET` | clé HS256 en base64 | obligatoire |
| `JWT_TTL_MINUTES` | durée de validité des jetons | `60` |
| `DEMO_MANUFACTURER_USERNAME` / `DEMO_MANUFACTURER_PASSWORD_BCRYPT` | compte fabricant | obligatoires |
| `DEMO_AUDITOR_USERNAME` / `DEMO_AUDITOR_PASSWORD_BCRYPT` | compte auditeur | obligatoires |
| `CORS_ALLOWED_ORIGINS` | origines autorisées, séparées par des virgules | obligatoire |
| `GATEWAY_CONNECT_TIMEOUT_MS` / `GATEWAY_RESPONSE_TIMEOUT` | timeouts vers le passport-service | `2000` / `15s` |
| `SERVER_PORT` | port HTTP | `8080` |

Toute variable obligatoire manquante empêche le démarrage (propriétés validées).

## Tests

```bash
mvn -f api-gateway/pom.xml test
```

| Classe | Type | Ce qui est vérifié |
|--------|------|--------------------|
| `AccessPolicyTest` | unitaire | 21 couples méthode / chemin et 6 couples niveau d'accès / rôle |
| `RoleAuthorizationManagerTest` | unitaire | lecture / écriture par rôle, anonyme, rôle inconnu |
| `JwtServiceTest` | unitaire | revendications émises, jeton expiré, mauvaise clé, secret trop court ou non base64 |
| `CredentialsServiceTest` | unitaire | bons identifiants, mauvais mot de passe, utilisateur inconnu |
| `GatewayIntegrationTest` | intégration (amont simulé) | `/auth/token` (200, 401, 400), sans jeton 401, mauvais rôle 403, bon rôle 200/201, route publique sans jeton, jeton expiré 401, émetteur inconnu 401, CORS (origine autorisée / refusée), propagation de `traceparent` et `X-Request-Id`, route inconnue, health public |

Le service amont est simulé par un serveur HTTP du JDK qui enregistre les requêtes reçues.
Aucun secret n'est écrit dans les tests : clé JWT et mots de passe sont générés à l'exécution.

## Image Docker

Build Maven multi-stage, puis JRE 21 Alpine, utilisateur non-root `tracechain`, `HEALTHCHECK`
sur l'Actuator. Le fichier d'exclusion est `Dockerfile.dockerignore`.

```bash
docker build -f api-gateway/Dockerfile -t tracechain/api-gateway .
docker image ls tracechain/api-gateway
docker run --rm --entrypoint id tracechain/api-gateway
```
