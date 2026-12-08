# Contrats et conventions partagés

Ce dossier est la **source de vérité** des interfaces entre services. Les deux parties (A et B)
le reçoivent à l'identique ; aucun service ne redéfinit un contrat localement.

| Fichier | Style | Producteur | Consommateur(s) |
|---------|-------|------------|-----------------|
| [openapi/passport-v1.yaml](openapi/passport-v1.yaml) | REST (OpenAPI 3.1) | passport-service | frontend, clients via api-gateway |
| [grpc/trace/v1/trace.proto](grpc/trace/v1/trace.proto) | gRPC (proto3) | trace-service | passport-service |
| [soap/compliance.xsd](soap/compliance.xsd) | SOAP (XSD, contract-first) | compliance-service | passport-service |

Le WSDL n'est pas écrit à la main : il est généré à partir du XSD par Spring WS
(`DefaultWsdl11Definition`) et publié sur `http://compliance-service:8083/ws/compliance.wsdl`.

## Services Docker et ports

Tous les services partagent le réseau Compose `tracechain-net` et se joignent par leur nom
de service (DNS de Docker Compose). Seuls trois ports sont publiés sur la machine hôte.

| Service Compose | Partie | Port interne | Publié sur l'hôte | Rôle |
|-----------------|--------|--------------|-------------------|------|
| `frontend` | B | 8080 (nginx non-root) | `FRONTEND_PORT` (3000) | Interface React |
| `api-gateway` | B | 8080 | `GATEWAY_PORT` (8080) | Point d'entrée unique, JWT, CORS |
| `passport-service` | A | 8081 (HTTP) | non | REST `/api/v1`, orchestration |
| `trace-service` | B | 9090 (gRPC), 8082 (Actuator) | non | Journal chaîné par hachage |
| `compliance-service` | A | 8083 (HTTP, SOAP sur `/ws`) | non | Organisme de certification simulé |
| `passport-db` | A | 5432 | non | PostgreSQL du passport-service |
| `trace-db` | B | 5432 | non | PostgreSQL du trace-service |
| `zipkin` | B | 9411 | `ZIPKIN_PORT` (9411) | Visualisation des traces |

Le stockage du compliance-service est une base H2 fichier (`/data/compliance`) sur le
volume nommé `compliance-data`.

## Routes exposées par la gateway

| Route externe | Cible | Authentification |
|---------------|-------|------------------|
| `POST /auth/token` | traité par la gateway | aucune (identifiants dans le corps) |
| `/api/v1/public/**` | passport-service `/api/v1/public/**` | aucune |
| `/public/passport/{lotCode}` | passport-service `/api/v1/public/passport/{lotCode}` | aucune |
| `/api/v1/**` | passport-service `/api/v1/**` | JWT ; écriture : `MANUFACTURER`, lecture et intégrité : `MANUFACTURER` ou `AUDITOR` |

Contrat de `POST /auth/token` : requête `{"username": "...", "password": "..."}` ; réponse 200
`{"accessToken": "...", "tokenType": "Bearer", "expiresIn": 3600, "roles": ["MANUFACTURER"]}` ;
identifiants invalides : 401 en `application/problem+json`.

## Variables d'environnement partagées

Toutes sont définies dans [`.env.example`](../.env.example) (à copier en `.env`).

| Variable | Utilisée par | Valeur de démonstration | Rôle |
|----------|--------------|-------------------------|------|
| `TRACE_GRPC_HOST` / `TRACE_GRPC_PORT` | passport-service, trace-service (port) | `trace-service` / `9090` | Adresse du serveur gRPC |
| `TRACE_GRPC_DEADLINE_MS` | passport-service | `2000` | Deadline de chaque appel gRPC |
| `COMPLIANCE_SOAP_URI` | passport-service | `http://compliance-service:8083/ws` | Point d'accès SOAP |
| `COMPLIANCE_CONNECT_TIMEOUT_MS` / `COMPLIANCE_READ_TIMEOUT_MS` | passport-service | `2000` / `3000` | Timeouts du WebServiceTemplate |
| `COMPLIANCE_LATENCY_MS` | compliance-service | `0` | Lenteur simulée (démo des timeouts) |
| `PASSPORT_SERVICE_URI` | api-gateway | `http://passport-service:8081` | Cible des routes |
| `PUBLIC_PASSPORT_BASE_URL` | passport-service | `http://localhost:3000/p` | URL encodée dans le QR code (`/p/{lotCode}`) |
| `JWT_SECRET` | api-gateway | 48 octets en base64 | Clé HS256 (au moins 32 octets) |
| `JWT_TTL_MINUTES` | api-gateway | `60` | Durée de validité du jeton |
| `DEMO_*_USERNAME` / `DEMO_*_PASSWORD_BCRYPT` | api-gateway | voir ci-dessous | Comptes de démonstration |
| `CORS_ALLOWED_ORIGINS` | api-gateway | `http://localhost:3000` | Origines autorisées |
| `GATEWAY_PUBLIC_URL` | frontend | `http://localhost:${GATEWAY_PORT}` (fixé dans Compose) | URL de la gateway vue par le navigateur, écrite dans `/config.js` au démarrage de nginx |
| `PASSPORT_DB_*`, `TRACE_DB_*`, `COMPLIANCE_DB_*` | bases et services | `*-demo-local` | Identifiants des bases |
| `ZIPKIN_ENDPOINT` | services Java | `http://zipkin:9411/api/v2/spans` | Export des spans |
| `TRACING_SAMPLING_PROBABILITY` | services Java | `1.0` | Taux d'échantillonnage |

Chaque service Java lit ces variables dans son `application.yml` (`${VARIABLE}`) ; aucune
valeur sensible n'est écrite dans le code.

### Comptes de démonstration

| Utilisateur | Mot de passe (démo) | Rôle |
|-------------|---------------------|------|
| `fabricant` | `Manufacturer-Demo-2026` | `MANUFACTURER` |
| `auditeur` | `Auditor-Demo-2026` | `AUDITOR` |

Seuls les hachages bcrypt (coût 10) figurent dans `.env.example`. Pour changer un mot de passe,
générer un nouveau hachage bcrypt et le placer entre guillemets simples dans `.env` (le
caractère `$` ne doit pas être interprété par Compose). Nouveau secret JWT :
`openssl rand -base64 48`.

## Politique de versionnement

**REST** : version majeure dans l'URI (`/api/v1`). Ajouts compatibles (nouveau champ de réponse,
nouveau paramètre optionnel, nouvel endpoint) dans v1 ; suppression ou changement de sens d'un
champ = `/api/v2`, servi en parallèle de v1 pendant la migration.

**gRPC** : version dans le paquet (`tracechain.trace.v1`) et dans le chemin du fichier.
- Compatible (reste en v1) : nouveau champ avec un numéro neuf, nouveau RPC, nouvelle valeur
  d'énumération ; les champs dont la présence compte sont déclarés `optional`.
- Suppression d'un champ : numéro et nom passent en `reserved` (jamais réutilisés).
- Incompatible (renommage de type, changement de type ou de numéro d'un champ) : nouveau paquet
  `tracechain.trace.v2` dans `grpc/trace/v2/`, le serveur expose v1 et v2 simultanément le
  temps que le passport-service migre.
- Exemple déjà présent : `reserved 15; reserved "signature";` dans `TraceEvent` interdit
  d'introduire en v1 une signature dont le modèle n'est prévu qu'en v2.

**SOAP** : version dans l'espace de noms (`https://tracechain.example/compliance/v1`). Ajout
d'un élément optionnel = compatible ; tout changement incompatible = nouvel espace de noms
`.../v2` et nouveau WSDL.

## Traçage distribué (identique dans chaque service Java)

Micrometer Tracing + OpenTelemetry, propagation W3C (`traceparent`), export des spans vers
Zipkin. À reproduire dans le compliance-service (phase 2) :

- dépendances (versions gérées par Spring Boot 4.1.2) : `spring-boot-micrometer-tracing-opentelemetry`,
  `io.micrometer:micrometer-tracing-bridge-otel`, `io.opentelemetry:opentelemetry-exporter-zipkin`,
  `spring-boot-zipkin` ; et non `spring-boot-starter-zipkin`, qui utilise le pont Brave ;
- `application.yml` :
  ```yaml
  management:
    tracing:
      sampling:
        probability: ${TRACING_SAMPLING_PROBABILITY:1.0}
      export:
        zipkin:
          endpoint: ${ZIPKIN_ENDPOINT:http://localhost:9411/api/v2/spans}
  logging:
    pattern:
      correlation: "[${spring.application.name:},%X{traceId:-},%X{spanId:-}] "
  ```
- côté serveur SOAP (Spring MVC), l'en-tête `traceparent` envoyé par le passport-service
  (`TracePropagationInterceptor`) est repris automatiquement : même traceId de la gateway
  jusqu'au compliance-service.

## Conventions transverses

- Erreurs REST : `application/problem+json` (ProblemDetail, RFC 9457, ex-RFC 7807).
- Correspondance gRPC → HTTP dans le passport-service : `NOT_FOUND` → 404,
  `INVALID_ARGUMENT` → 400, `DEADLINE_EXCEEDED` → 504, `UNAVAILABLE` → 503,
  `FAILED_PRECONDITION` (chaîne corrompue) → 409, tout autre statut → 502.
- Faute SOAP `VerifyCertificateFault` (code `CERTIFICATE_EXPIRED` ou `CERTIFICATE_NOT_FOUND`)
  → 422 côté REST ; compliance-service injoignable → repli `CERTIFICATE_UNVERIFIED`, pas d'erreur.
- Hachage de la chaîne : `hex(SHA-256(previousHash + lotId + type + payload + timestamp))`,
  `previousHash = "GENESIS"` pour le premier maillon, horodatage ISO-8601 UTC à la milliseconde.
- Horodatages exposés en ISO-8601 UTC ; identifiants REST numériques (`int64`), identifiants
  d'événements en UUID.
