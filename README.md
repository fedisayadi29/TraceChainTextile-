# TraceChain Textile

[![CI](../../actions/workflows/ci.yml/badge.svg)](../../actions/workflows/ci.yml)

Passeport numérique de produit (DPP) pour les exportateurs textiles tunisiens. Chaque lot exporté
reçoit une identité numérique : ses opérations de fabrication sont inscrites dans un journal
infalsifiable (chaîne de hachage SHA-256), ses certificats sont vérifiés auprès d'un organisme
de certification simulé, son passeport public est consultable par QR code sans compte, et un
lot défectueux peut être rappelé.

Mini-projet « Architecture SOA et Services Web » (Dr. Ing. Ghada Feki) : Fedi Sayadi et Arij Nasr.
Rapport : [docs/rapport/Rapport_TraceChain.pdf](docs/rapport/Rapport_TraceChain.pdf) ; présentation :
[docs/presentation/](docs/presentation/).

## Architecture

```mermaid
flowchart TB
    browser([Navigateur]) -->|HTTP| frontend[frontend<br/>React + nginx :3000]
    browser -->|REST + JWT| gateway[api-gateway<br/>Spring Cloud Gateway :8080]
    gateway -->|REST /api/v1| passport[passport-service<br/>REST]
    passport -->|gRPC, deadline 2 s| trace[trace-service<br/>gRPC]
    passport -->|SOAP, timeouts 2 s / 3 s,<br/>retry + circuit breaker + repli| compliance[compliance-service<br/>SOAP contract-first]
    passport --- pdb[(passport-db<br/>PostgreSQL)]
    trace --- tdb[(trace-db<br/>PostgreSQL)]
    compliance --- cdb[(H2 fichier<br/>volume compliance-data)]
    gateway & passport & trace & compliance -.->|spans| zipkin[zipkin :9411]
```

| Service | Style | Rôle | Partie |
|---------|-------|------|--------|
| [passport-service](passport-service/README.md) | REST `/api/v1` | produits, lots, opérations, passeport, QR code, rappels ; orchestre les appels gRPC et SOAP | A |
| [compliance-service](compliance-service/README.md) | SOAP (contract-first) | organisme de certification simulé : `VerifyCertificate`, `GetSupplierDeclaration` | A |
| [trace-service](trace-service/README.md) | gRPC | journal chaîné par SHA-256, historique en streaming, vérification d'intégrité | B |
| [api-gateway](api-gateway/README.md) | HTTP | point d'entrée unique, JWT HS256, rôles MANUFACTURER / AUDITOR, CORS | B |
| [frontend](frontend/README.md) | React | interface web ; n'appelle que la gateway | B |

Contrats : [contracts/](contracts/README.md) (OpenAPI 3.1, `.proto`, XSD ; le WSDL est généré
par le compliance-service).

## Prérequis

- **Docker avec Docker Compose v2.20 ou plus récent** (le `docker-compose.yml` racine assemble
  les deux parties par `include:`). Rien d'autre n'est nécessaire pour lancer l'application.
- Pour les tests hors conteneur : JDK 21, Maven 3.9, Node 24.
- Sous Windows : lancer les scripts `scripts/*.sh` dans **Git Bash**, et extraire le dépôt dans
  un chemin court (la génération gRPC dépasse sinon la limite Windows de 260 caractères).

## Lancement (une seule commande)

```bash
cp .env.example .env
docker compose up --build          # ou, en arrière-plan : docker compose up --build -d
docker compose ps                  # les 8 services passent « healthy » (environ 70 s une fois les images construites)
```
Arrêt : `docker compose down` (ajouter `-v` pour effacer aussi les bases).

## Ports et URL

| URL | Contenu |
|-----|---------|
| http://localhost:3000 | interface web |
| http://localhost:8080 | api-gateway, seul point d'entrée de l'API (`/auth/token`, `/api/v1/**`, `/public/passport/{lotCode}`) |
| http://localhost:8080/swagger-ui.html | Swagger UI du passport-service (sans jeton) ; spécification : http://localhost:8080/v3/api-docs |
| http://localhost:9411 | Zipkin (traces distribuées) |

Les services internes ne sont pas publiés sur la machine : ils se joignent par le DNS de Compose
(passport 8081, trace 9090 gRPC et 8082 Actuator, compliance 8083, bases 5432). Le WSDL se lit
depuis le réseau Compose :
```bash
docker compose exec compliance-service wget -qO- http://localhost:8083/ws/compliance.wsdl
```
Variables et ports détaillés : [contracts/README.md](contracts/README.md).

## Comptes de démonstration

`.env.example` ne contient que des valeurs de démonstration : les deux comptes y sont définis par
leur nom et le **hachage bcrypt** de leur mot de passe, jamais en clair.

| Utilisateur | Mot de passe de démonstration | Rôle |
|-------------|-------------------------------|------|
| `fabricant` | `Manufacturer-Demo-2026` | MANUFACTURER : lecture et écriture |
| `auditeur` | `Auditor-Demo-2026` | AUDITOR : lecture et vérification d'intégrité |

Pour définir vos propres valeurs dans `.env` (jamais commité) :
```bash
docker run --rm httpd:2.4-alpine htpasswd -nbBC 10 fabricant 'NouveauMotDePasse'   # copier la partie après « fabricant: »
openssl rand -base64 48                                                             # nouveau JWT_SECRET
```
Placer le hachage entre guillemets simples dans `.env` (`DEMO_MANUFACTURER_PASSWORD_BCRYPT='$2y$10$...'`),
pour que Compose n'interprète pas les `$`.

## Exemples d'appels

REST, via la gateway :
```bash
TOKEN=$(curl -s -X POST localhost:8080/auth/token -H 'Content-Type: application/json' \
  -d '{"username":"fabricant","password":"Manufacturer-Demo-2026"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')

LOT_ID=$(curl -s -X POST localhost:8080/api/v1/lots -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"lotCode":"LOT-2026-777001","productId":1,"quantity":120,"originCountry":"TN"}' | sed 's/^{"id":\([0-9]*\).*/\1/')  # 201

curl -s -X POST localhost:8080/api/v1/lots/$LOT_ID/operations -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"type":"DYEING","site":"Teinturerie","certificateId":"GOTS-2026-0001"}'      # 201, "certificateStatus":"VERIFIED"

curl -s localhost:8080/api/v1/lots/$LOT_ID/integrity -H "Authorization: Bearer $TOKEN"    # "valid":true
curl -s localhost:8080/public/passport/LOT-2026-777001                                  # passeport public, sans jeton
```
Le code de lot est unique : pour rejouer ces exemples, changer `LOT-2026-777001`.
Certificats de démonstration : `GOTS-2026-0001` valide, `OEKO-2023-0007` expiré (422),
`GOTS-2024-0042` révoqué (422), tout autre identifiant inconnu (422).

gRPC, avec grpcurl dans le réseau Compose (réflexion activée sur le trace-service), sur le lot
créé par l'exemple REST ci-dessus (`$LOT_ID`) ; un lot sans opération répond `NotFound` :
```bash
docker run --rm --network tracechain-net fullstorydev/grpcurl:v1.9.3 -plaintext trace-service:9090 list
docker run --rm --network tracechain-net fullstorydev/grpcurl:v1.9.3 -plaintext \
  -d "{\"lot_id\":\"$LOT_ID\"}" trace-service:9090 tracechain.trace.v1.TraceService/GetHistory   # flux de maillons
docker run --rm --network tracechain-net fullstorydev/grpcurl:v1.9.3 -plaintext \
  -d "{\"lot_id\":\"$LOT_ID\"}" trace-service:9090 tracechain.trace.v1.TraceService/VerifyChain  # "valid": true
```

SOAP, enveloppe envoyée au compliance-service depuis le réseau Compose :
```bash
docker compose exec passport-service wget -qO- --header 'Content-Type: text/xml; charset=utf-8' \
  --post-data '<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:c="https://tracechain.example/compliance/v1"><soapenv:Body><c:VerifyCertificateRequest><c:certificateId>GOTS-2026-0001</c:certificateId></c:VerifyCertificateRequest></soapenv:Body></soapenv:Envelope>' \
  http://compliance-service:8083/ws
```

## Tests et démonstrations

| Commande | Contenu |
|----------|---------|
| `mvn test` | les 4 modules Java : unitaires, intégration REST (MockMvc), gRPC (serveur in-process), SOAP (MockWebServiceClient et HTTP), Testcontainers si Docker est présent |
| `cd frontend && npm ci && npm test` | tests du frontend (Vitest) |
| `scripts/smoke-test.sh` | parcours complet via la gateway, de l'attente « healthy » jusqu'à la trace Zipkin (OK / ÉCHEC par étape) |
| `scripts/demo-integrite.sh` | fraude détectée : falsification d'un maillon (`scripts/tamper.sql`), vérification d'intégrité |
| `scripts/demo-panne.sh` | résilience : panne du compliance-service, repli, circuit breaker, lenteur simulée |
| `scripts/api-scenarios.sh` | scénarios API en curl et grpcurl |
| `postman/` | collection Postman (`newman run`, voir [postman/README.md](postman/README.md)) |

Les scripts lisent les mots de passe de démonstration dans l'environnement :
```bash
export DEMO_MANUFACTURER_PASSWORD=Manufacturer-Demo-2026 DEMO_AUDITOR_PASSWORD=Auditor-Demo-2026
scripts/smoke-test.sh
```

### Scénario de panne
`scripts/demo-panne.sh` arrête le compliance-service (`docker compose stop compliance-service`),
enchaîne des opérations certifiées (enregistrées avec `CERTIFICATE_UNVERIFIED`, jamais d'erreur
500), lit l'état du disjoncteur (`OPEN`) dans l'Actuator, redémarre le service (`HALF_OPEN` puis
`CLOSED`) et simule enfin une lenteur de 5 s (`COMPLIANCE_LATENCY_MS=5000`).

L'intégration continue (`.github/workflows/ci.yml`) construit et teste tous les modules, le
frontend, la configuration Compose et les cinq images.

## Structure du dépôt

```
contracts/            contrats partagés : openapi/, grpc/trace/v1/, soap/ (source de vérité)
passport-service/     REST, orchestration gRPC + SOAP, résilience           (partie A)
compliance-service/   SOAP contract-first, H2                                (partie A)
trace-service/        gRPC, chaîne de hachage                                (partie B)
api-gateway/          Spring Cloud Gateway, JWT                              (partie B)
frontend/             React + Vite + nginx                                   (partie B)
compose/              compose.part-a.yml, compose.part-b.yml (assemblés par docker-compose.yml)
scripts/              smoke-test, démonstrations, tamper.sql
postman/              collection de tests manuels
docs/                 sujet, rapport, présentation, matrice de la grille, FAQ, audit
```

## Répartition du travail

| Partie A : Fedi Sayadi | Partie B : Arij Nasr |
|------------------------|----------------------|
| socle commun (contrats, pom parent, Compose racine) | trace-service (gRPC, chaîne de hachage, fraude) |
| passport-service (REST, clients gRPC et SOAP, résilience, QR, rappels) | api-gateway (JWT, rôles, CORS) |
| compliance-service (SOAP contract-first) | frontend React |
| Compose partie A, Postman, démonstration de panne | Compose partie B, Zipkin, CI, Testcontainers, démonstration d'intégrité |
| rapport : chapitres 1, 2, 4, 6 ; présentation | rapport : chapitres 3, 5, 7, 8 et assemblage ; README |
