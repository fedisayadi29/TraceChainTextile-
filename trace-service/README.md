# trace-service (gRPC) : partie B, Arij Nasr

Tient le journal des événements de traçabilité de chaque lot, chaîné par hachage SHA-256,
et détecte toute falsification. Appelé uniquement par le passport-service.

| Élément | Valeur |
|---------|--------|
| Contrat | [contracts/grpc/trace/v1/trace.proto](../contracts/grpc/trace/v1/trace.proto) (paquet `tracechain.trace.v1`) |
| RPC | `RecordEvent` (unaire), `GetHistory` (streaming serveur), `VerifyChain` (unaire) |
| Ports | 9090 (gRPC, réflexion serveur activée), 8082 (Actuator HTTP) |
| Base | PostgreSQL `trace-db`, schéma géré par Flyway (`src/main/resources/db/migration`) |
| Pile | Java 21, Spring Boot 4.1.2, support gRPC officiel de Boot (spring-grpc 1.1.2) |

## Fonctionnement

**Hachage chaîné** : `hash = hex(SHA-256(previousHash + lotId + type + payload + timestamp))`,
avec `previousHash = "GENESIS"` pour le premier maillon, `type` au format du contrat
(`EVENT_TYPE_WEAVING`…) et `timestamp` en ISO-8601 UTC à la milliseconde
(`2026-12-01T08:21:26.375Z`). Le payload JSON est réécrit sous forme compacte avant hachage.

**Concurrence** : chaque lot a une ligne de tête dans `lot_chain`. Un ajout crée cette
ligne si besoin (`INSERT ... ON CONFLICT DO NOTHING`), la verrouille (`SELECT ... FOR UPDATE`),
puis insère le maillon dans la même transaction. Deux ajouts simultanés sur un même lot
sont donc sérialisés, alors que des lots différents restent traités en parallèle. La
contrainte unique `(lot_id, sequence)` sert de filet de sécurité.

**Intégrité** : `VerifyChain` recalcule toute la chaîne et renvoie l'indice du premier maillon
incohérent (contenu altéré, `previous_hash` rompu, séquence discontinue ou derniers maillons
supprimés). Un ajout sur une chaîne déjà corrompue est refusé.

| Situation | Statut gRPC |
|-----------|-------------|
| `lot_id` mal formé, type `EVENT_TYPE_UNSPECIFIED`, payload non JSON ou trop long, `from_sequence` négatif | `INVALID_ARGUMENT` |
| Lot sans aucun événement (`GetHistory`, `VerifyChain`) | `NOT_FOUND` |
| `RecordEvent` sur une chaîne déjà corrompue | `FAILED_PRECONDITION` |
| Erreur inattendue (détail journalisé, jamais renvoyé au client) | `INTERNAL` |

La traduction est centralisée dans `GrpcExceptionAdvice` (`@GrpcAdvice`). L'intercepteur
global `LoggingServerInterceptor` journalise chaque appel (méthode, statut, durée) sur la
sortie standard.

## Configuration (variables d'environnement uniquement)

| Variable | Rôle | Défaut |
|----------|------|--------|
| `TRACE_DB_URL` | URL JDBC PostgreSQL | obligatoire |
| `TRACE_DB_USER` / `TRACE_DB_PASSWORD` | identifiants de la base | obligatoires |
| `GRPC_SERVER_PORT` | port gRPC | `9090` |
| `SERVER_PORT` | port HTTP de l'Actuator | `8082` |

Actuator : `/actuator/health` (avec sondes `liveness` / `readiness`), `/actuator/info`,
`/actuator/prometheus`.

## Lancer les tests

```bash
mvn -f trace-service/pom.xml test
```

Les tests d'intégration démarrent un vrai PostgreSQL 17 embarqué (binaires zonky) : Docker
n'est pas nécessaire. `TraceTestcontainersTest` rejoue le scénario sur l'image
`postgres:17-alpine` quand un moteur Docker est disponible (CI) ; sinon il est ignoré.

| Classe | Type | Ce qui est vérifié |
|--------|------|--------------------|
| `HashCalculatorTest` | unitaire | vecteur de référence calculé hors Java, format de l'horodatage, sensibilité de chaque champ |
| `ChainVerifierTest` | unitaire | chaîne valide, vide, maillon altéré, hachage réécrit, maillon supprimé au milieu ou en fin |
| `PayloadNormalizerTest` | unitaire | compaction, JSON invalide, non-objet, trop long |
| `TraceEventServiceTest` | unitaire (Mockito) | chaînage sur GENESIS, rejet avant accès base, refus sur chaîne corrompue |
| `TraceGrpcIntegrationTest` | intégration in-process | 3 × RecordEvent, streaming, `from_sequence`, falsification détectée, INVALID_ARGUMENT, NOT_FOUND, FAILED_PRECONDITION |
| `TraceGrpcInternalErrorTest` | intégration in-process | INTERNAL sans fuite du message interne |
| `TraceGrpcConcurrencyTest` | intégration in-process | 24 RecordEvent simultanés sur un lot → séquences 0 à 23, chaîne valide |
| `LoggingServerInterceptorTest` | intégration in-process | les appels en erreur sont journalisés avec leur statut |
| `TraceTestcontainersTest` | Testcontainers | même scénario sur `postgres:17-alpine` |

## Appels manuels (grpcurl)

```bash
grpcurl -plaintext localhost:9090 list
grpcurl -plaintext -d '{"lot_id":"LOT-2026-005","type":"EVENT_TYPE_WEAVING","payload":"{\"site\":\"Monastir\"}"}' \
  localhost:9090 tracechain.trace.v1.TraceService/RecordEvent
grpcurl -plaintext -d '{"lot_id":"LOT-2026-005"}' localhost:9090 tracechain.trace.v1.TraceService/GetHistory
grpcurl -plaintext -d '{"lot_id":"LOT-2026-005"}' localhost:9090 tracechain.trace.v1.TraceService/VerifyChain
```

Le port 9090 n'est pas publié par Compose. Depuis l'hôte, ajouter temporairement
`ports: ["9090:9090"]`, ou lancer grpcurl dans le réseau `tracechain-net`.

## Démonstration de fraude

```bash
docker compose exec -T trace-db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < scripts/tamper.sql
```

[scripts/tamper.sql](../scripts/tamper.sql) remplace le lieu de fabrication du maillon 1 du lot
le plus récemment modifié. `VerifyChain` renvoie alors `first_corrupted_index = 1`.

## Image Docker

Construite depuis la racine du dépôt : build Maven multi-stage, puis JRE 21 Alpine, utilisateur
non-root `tracechain`, `HEALTHCHECK` sur l'Actuator. Le fichier d'exclusion est
`Dockerfile.dockerignore`.

```bash
docker build -f trace-service/Dockerfile -t tracechain/trace-service .
docker image ls tracechain/trace-service
docker run --rm --entrypoint id tracechain/trace-service
```
