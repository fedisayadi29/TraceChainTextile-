# passport-service (REST) : partie A, Fedi Sayadi

Service métier exposé aux clients (via l'api-gateway) : produits, lots, opérations de
fabrication, passeport numérique (DPP) avec QR code, rappels de lot. Il orchestre les deux
autres services :

- **trace-service en gRPC** (`RecordEvent`, `GetHistory` en streaming, `VerifyChain`), avec une
  deadline de 2 s posée sur chaque appel (`withDeadlineAfter`) ;
- **compliance-service en SOAP** (`VerifyCertificate`) via `WebServiceTemplate` : timeouts de
  2 s (connexion) et 3 s (lecture), Retry avec backoff exponentiel, CircuitBreaker
  Resilience4j et repli `CERTIFICATE_UNVERIFIED`.

| Élément | Valeur |
|---------|--------|
| Contrat | [contracts/openapi/passport-v1.yaml](../contracts/openapi/passport-v1.yaml) (OpenAPI 3.1, 15 opérations, synchronisé avec springdoc) |
| Spécification d'exécution | `/v3/api-docs` (springdoc), Swagger UI : `/swagger-ui.html` |
| Port interne | 8081 (accès externe uniquement via l'api-gateway) |
| Base | PostgreSQL `passport-db`, schéma et jeu de démonstration gérés par Flyway |
| Pile | Java 21, Spring Boot 4.1.2, Spring gRPC (client), Spring WS 5 (client), Resilience4j 2.4.0, MapStruct, ZXing, springdoc 3.1.1 |

## Architecture en couches

```
web/                 contrôleurs REST + ApiExceptionHandler (@RestControllerAdvice -> ProblemDetail)
service/             règles métier ; appels distants hors transaction
client/trace/        client gRPC (stub généré depuis contracts/grpc) + mappage des statuts
client/compliance/   client SOAP (classes JAXB générées depuis contracts/soap) + Retry/CircuitBreaker/repli
repository/          Spring Data JPA
mapper/              MapStruct : entité -> DTO (aucune entité JPA n'est exposée)
dto/, model/         records d'entrée et de sortie ; entités Product, Lot, Passport, Recall
```

## Endpoints

| Méthode et URI | Succès | Erreurs |
|----------------|--------|---------|
| `GET /api/v1/products?page&size&sort` | 200 | 400 |
| `POST /api/v1/products` | 201 + `Location` | 400, 409 |
| `GET / PUT / DELETE /api/v1/products/{id}` | 200 / 200 / 204 | 400, 404, 409 |
| `GET /api/v1/lots?page&size&sort&status` | 200 | 400 |
| `POST /api/v1/lots` | 201 + `Location` | 400, 409, 422 |
| `GET /api/v1/lots/{id}` | 200 | 404 |
| `POST /api/v1/lots/{id}/operations` | 201 + `Location` (timeline) | 400, 404, 409 (lot rappelé, chaîne corrompue), 422 (certificat refusé), 502, 503, 504 |
| `GET /api/v1/lots/{id}/timeline` | 200 | 404, 502, 503, 504 |
| `GET /api/v1/lots/{id}/integrity` | 200 | 404, 502, 503, 504 |
| `GET /api/v1/lots/{id}/passport` | 200 | 404 |
| `GET /api/v1/lots/{id}/passport/qr` | 200 `image/png` | 404 |
| `POST /api/v1/lots/{id}/recall` | 201 + `Location` (lot) | 400, 404, 409, 502, 503, 504 |
| `GET /api/v1/public/passport/{lotCode}` | 200 (public) | 404, 502, 503, 504 |

Toutes les erreurs sont en `application/problem+json`.

### Opération de fabrication

1. Lot introuvable : 404 ; lot rappelé : 409.
2. Si `certificateId` est fourni : appel SOAP `VerifyCertificate`.
   - Certificat valide : `VERIFIED`.
   - Faute SOAP `CERTIFICATE_EXPIRED` ou `CERTIFICATE_NOT_FOUND`, ou certificat révoqué
     (`valid=false`) : **422**, avec `reason` et `certificateId` dans le ProblemDetail ;
     rien n'est enregistré.
   - Panne technique (connexion refusée, timeout, HTTP 5xx, faute sans détail) ou disjoncteur
     ouvert : **repli `CERTIFICATE_UNVERIFIED`**, l'opération est quand même enregistrée
     (jamais de 500).
3. Ajout du maillon dans la chaîne (gRPC `RecordEvent`). Le payload contient `site`, `notes`,
   `certificateId` et `certificateStatus`.
4. Une opération `SHIPPING` fait passer le lot de `IN_PRODUCTION` à `SHIPPED`.

### Correspondance des statuts gRPC

| Statut gRPC du trace-service | HTTP |
|------------------------------|------|
| `NOT_FOUND` | 404 (timeline et intégrité d'un lot sans événement : liste vide, chaîne valide) |
| `INVALID_ARGUMENT` | 400 |
| `DEADLINE_EXCEEDED` (deadline 2 s) | 504 |
| `UNAVAILABLE` | 503 |
| `FAILED_PRECONDITION` (chaîne déjà corrompue) | 409 |
| tout autre statut | 502 |

### Résilience de l'appel SOAP (`resilience4j.*.instances.compliance`)

| Paramètre | Valeur |
|-----------|--------|
| Timeouts | connexion 2 s, lecture 3 s |
| Retry | 3 tentatives, attente 200 ms puis 400 ms (backoff exponentiel ×2) |
| CircuitBreaker | fenêtre de 10 appels, minimum 5, ouverture à 50 % d'échecs, 30 s ouvert, 2 appels d'essai en semi-ouvert |
| Comptés comme échecs | `WebServiceIOException`, `WebServiceTransportException`, faute SOAP sans détail |
| Ignorés | refus métier du certificat (ni rejoués, ni comptés) |

L'état du disjoncteur est exposé par l'Actuator : `/actuator/circuitbreakers` et `/actuator/retries`.

## Configuration (variables d'environnement uniquement)

| Variable | Rôle | Défaut |
|----------|------|--------|
| `PASSPORT_DB_URL` / `PASSPORT_DB_USER` / `PASSPORT_DB_PASSWORD` | base PostgreSQL | obligatoires |
| `TRACE_GRPC_HOST` / `TRACE_GRPC_PORT` | adresse du trace-service | obligatoires |
| `TRACE_GRPC_DEADLINE_MS` | deadline de chaque appel gRPC | `2000` |
| `COMPLIANCE_SOAP_URI` | point d'accès SOAP | obligatoire |
| `COMPLIANCE_CONNECT_TIMEOUT_MS` / `COMPLIANCE_READ_TIMEOUT_MS` | timeouts SOAP | `2000` / `3000` |
| `PUBLIC_PASSPORT_BASE_URL` | base de l'URL encodée dans le QR code | obligatoire |
| `SERVER_PORT` | port HTTP | `8081` |

## Tests

```bash
mvn -f passport-service/pom.xml test
```

74 tests, dont la création concurrente du passeport (`PassportTestcontainersTest` est ignoré sans Docker). Les tests d'intégration utilisent un vrai PostgreSQL 17
embarqué, le serveur gRPC in-process (trace-service simulé par `FakeTraceService`) et
`MockWebServiceServer` (compliance-service simulé, chaque requête validée contre le XSD).

| Classe | Ce qui est vérifié |
|--------|--------------------|
| `CertificateVerifierTest` | valide, révoqué, faute métier ni rejouée ni comptée, 3 tentatives puis repli, retry qui réussit, CLOSED -> OPEN puis court-circuit |
| `TraceStatusMappingTest` | 7 statuts gRPC -> HTTP |
| `RecallServiceTest`, `OperationServiceTest`, `LotTest` | règles du rappel, des opérations et des statuts du lot |
| `TraceabilityIntegrationTest` | certificat valide / expiré / inconnu / révoqué, compliance injoignable -> repli, gRPC indisponible -> 503, deadline -> 504, timeline (streaming), intégrité, passeport, QR décodé, rappel, passeport public |
| `ComplianceTimeoutIntegrationTest` | vrai serveur SOAP lent : 3 timeouts de lecture puis repli |
| `CircuitBreakerIntegrationTest` | état lu dans `/actuator/circuitbreakers` : CLOSED -> OPEN, puis plus aucun appel SOAP |
| tests de la phase 4 | produits, lots, pagination, validation, OpenAPI |

## Scénario de bout en bout avec Docker (à exécuter sur un poste équipé)

Démo de panne, réalisable dès maintenant sans le compliance-service :

```bash
cp .env.example .env
docker compose up -d --build passport-db trace-db trace-service passport-service api-gateway
TOKEN=$(curl -s -X POST localhost:8080/auth/token -H 'Content-Type: application/json' \
  -d '{"username":"fabricant","password":"Manufacturer-Demo-2026"}' | jq -r .accessToken)
H="Authorization: Bearer $TOKEN"
curl -i -X POST localhost:8080/api/v1/lots/4/operations -H "$H" -H 'Content-Type: application/json' \
  -d '{"type":"WEAVING","site":"Atelier de tissage - Monastir"}'
for c in GOTS-2026-0001 OEKO-2026-0012 GOTS-2026-0001; do
  curl -s -X POST localhost:8080/api/v1/lots/4/operations -H "$H" -H 'Content-Type: application/json' \
    -d "{\"type\":\"DYEING\",\"site\":\"Teinturerie\",\"certificateId\":\"$c\"}"; echo
done                                      # certificateStatus = CERTIFICATE_UNVERIFIED
docker compose exec passport-service wget -qO- http://localhost:8081/actuator/circuitbreakers   # state OPEN
curl -s localhost:8080/api/v1/lots/4/timeline -H "$H"
curl -s localhost:8080/api/v1/lots/4/integrity -H "$H"
curl -s -o qr.png localhost:8080/api/v1/lots/4/passport/qr -H "$H"
curl -i -X POST localhost:8080/api/v1/lots/4/recall -H "$H" -H 'Content-Type: application/json' \
  -d '{"reason":"Défaut de teinture détecté par la marque"}'
curl -s localhost:8080/public/passport/LOT-2026-004
```

Scénario complet, une fois le compliance-service livré (phase 2) :

```bash
docker compose up -d --build
# opérations avec un certificat valide, expiré puis inconnu (identifiants du jeu de données du
# compliance-service) : 201 VERIFIED, 422 CERTIFICATE_EXPIRED, 422 CERTIFICATE_NOT_FOUND
docker compose stop compliance-service      # panne simulée
# nouvelles opérations certifiées : 201 CERTIFICATE_UNVERIFIED, puis disjoncteur OPEN
docker compose exec passport-service wget -qO- http://localhost:8081/actuator/circuitbreakers
docker compose start compliance-service     # après 30 s : HALF_OPEN, puis CLOSED au retour des succès
```

## Image Docker

Construite depuis la racine du dépôt (le build lit `contracts/` pour générer les stubs gRPC
et les classes JAXB) : build Maven multi-stage, puis JRE 21 Alpine, utilisateur non-root
`tracechain`, `HEALTHCHECK` sur l'Actuator. Le fichier d'exclusion est `Dockerfile.dockerignore`.

```bash
docker build -f passport-service/Dockerfile -t tracechain/passport-service .
docker run --rm --entrypoint id tracechain/passport-service
```
