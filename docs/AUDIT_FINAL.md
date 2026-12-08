# Audit final : TraceChain Textile (phase 15, 2026-12-01)

Audit « correcteur sévère » de la grille de l'énoncé (`docs/sujet/Mini-projet_SOA2026.md`, §5).
Chaque preuve ci-dessous vient d'une commande réellement exécutée le 2026-12-01, sur une copie
propre du dépôt (découpage A/B puis fusion), avec Docker Desktop 4.101.0. Détails et sorties :
`docs/rapport/notes-difficultes.md` (D51 à D59).

## 1. Critères de la grille

### 1. Conception et découpage (3 pts) : 3 / 3
| Exigence « complet » | Preuve |
|---|---|
| Sujet riche et cohérent | fiche `docs/sujet/TraceChain_Textile_Fiche_Sujet.pdf` : 4 rubriques, 7 ressources (Produit, Lot, Passeport, Rappel, Événement, Certificat, Fournisseur) |
| Services autonomes, une base chacun | passport-db, trace-db (PostgreSQL), H2 sur volume (compliance) ; gateway sans état |
| Chaque protocole justifié | fiche §3, `contracts/README.md` ; à reprendre au rapport ch. 3 |
| Schéma exact | fiche p. 2 et `README.md` (Mermaid) conformes aux services réellement démarrés (`docker compose ps` : 8 services) |

### 2. Service REST (3 pts) : 3 / 3
| Exigence | Preuve |
|---|---|
| URI, verbes, codes justes | `scripts/api-scenarios.sh` sur Docker, code 0 : 201, 200, 204, 400, 401, 403, 404, 409, 422 ; 503 et 504 par tests d'intégration |
| Validation, erreurs centralisées | Jakarta Validation dans `dto/`, `ApiExceptionHandler` → `application/problem+json` |
| OpenAPI fourni et à jour | `contracts/openapi/passport-v1.yaml` valide (3.1.0, 15 opérations) ; comparaison springdoc : « implémentation conforme au contrat », 0 écart |
| Versionnement | `/api/v1` |

### 3. Service gRPC (2,5 pts) : 2,5 / 2,5
| Exigence | Preuve |
|---|---|
| .proto propre et versionné | `contracts/grpc/trace/v1/trace.proto`, paquet `tracechain.trace.v1`, `reserved`, champs `optional` |
| Unaire + streaming opérationnels | grpcurl dans le réseau Compose : `list`, `GetHistory` (3 messages), `VerifyChain` |
| Statuts adaptés | INVALID_ARGUMENT, NOT_FOUND, FAILED_PRECONDITION (409 après `tamper.sql`), INTERNAL |
| Deadline utilisée | `TraceClient` : `withDeadlineAfter` 2 s à chaque appel ; 504 testé |
| Évolution pensée | politique v1 → v2 dans `contracts/README.md` |

### 4. Service SOAP (2,5 pts) : 2,5 / 2,5
| Exigence | Preuve |
|---|---|
| XSD écrit avant le code | `contracts/soap/compliance.xsd` (phase 1) ; classes JAXB générées par Maven ; l'historique Git doit le montrer (XSD commité avant `compliance-service/src`) |
| WSDL généré et valide | `DefaultWsdl11Definition` ; servi par le conteneur : 2 opérations, 2 fautes, `soap:address` |
| Au moins deux opérations | `VerifyCertificate`, `GetSupplierDeclaration` |
| SOAP Fault géré | `ComplianceFaultResolver` : faute Client + détail ; côté client : 422 `CERTIFICATE_EXPIRED` / `CERTIFICATE_NOT_FOUND` (smoke-test) |

### 5. Docker et orchestration (3 pts) : 3 / 3
| Exigence | Preuve |
|---|---|
| Dockerfiles multi-stage, images légères | 5 Dockerfiles à 2 étapes, JRE Alpine / nginx-unprivileged ; environ 305 Mo décompressés par service Java (D59 : 218 Mo de base Alpine + JRE), frontend 82 Mo |
| Non-root | `id` : uid 100 (tracechain) ×4, uid 101 (nginx) |
| Compose complet | réseau `tracechain-net`, 3 volumes nommés, 8 healthchecks, `depends_on: service_healthy`, `restart` |
| Une commande sur machine neuve | copie propre + `.env` seul : `docker compose up --build -d` code 0, 8/8 healthy en 70 s |

### 6. Cloud-native et résilience (3 pts) : 3 / 3
| Exigence | Preuve |
|---|---|
| Configuration externalisée, aucun secret en dur | grep du dépôt et des tests : valeurs de démo uniquement dans `.env.example` (et mots de passe de démo documentés dans `contracts/README.md`) ; tests : secrets générés (`UUID`, `crypto.randomUUID`) ; `.env` ignoré et absent |
| Sans état, Actuator, logs stdout | Actuator health/info/prometheus ; traceId dans chaque ligne de log |
| Timeouts sur tout appel réseau | voir §3 ci-dessous (aucun appel sans délai explicite après correction) |
| Retry / circuit breaker / repli démontrés par une panne | `scripts/demo-panne.sh` sur Docker, code 0 : CLOSED → 3 replis → OPEN → HALF_OPEN → CLOSED ; lenteur 5 s → repli en 9,66 s |

### 7. Qualité du code et tests (1,5 pt) : 0,75 / 1,5 aujourd'hui, 1,5 après la phase 14
| Exigence | Preuve / écart |
|---|---|
| Couches | controller/endpoint → service → repository, mapper, dto dans chaque service |
| Tests unitaires et d'intégration verts | `mvn test` : 175 tests, 0 échec, 0 ignoré (Testcontainers exécutés) ; frontend 26 tests |
| **Historique Git régulier de chaque membre** | **ÉCART : aucun dépôt Git encore.** Phase 14 (`GIT_WORKFLOW_A/B.md`, 18 commits chacun, faits par vous) |

### 8. Documentation et soutenance (1,5 pt) : 0,5 / 1,5 aujourd'hui
| Exigence | Preuve / écart |
|---|---|
| README permettant de tout lancer | `README.md` : sujet, schéma, prérequis, lancement, ports/URL, exemples ; exemples exécutés tels quels (code 0) |
| **Rapport clair (PDF 8 à 12 pages)** | **ÉCART : absent** (phase 11) |
| **Démonstration fluide, présentation** | **ÉCART : présentation absente** (phase 12) ; scripts de démo tous verts sur Docker |
| Réponses individuelles | FAQ de soutenance absentes (phase 13) |

### Bonus (jusqu'à +2, « démontrés »)
| Bonus | Statut | Preuve |
|---|---|---|
| JWT sur la gateway | démontré | smoke-test : 401 sans jeton, 401 jeton forgé, 403 auditeur en écriture, 200 auditeur en lecture |
| Testcontainers | démontré | `PassportTestcontainersTest`, `TraceTestcontainersTest` exécutés (PostgreSQL éphémère), verts |
| Traçage distribué | démontré | une trace de 11 spans traverse api-gateway, passport-service, compliance-service, trace-service (Zipkin) |
| CI GitHub Actions | **non démontré** | `ci.yml` écrit, jamais exécuté (pas de dépôt distant) ; actionlint non exécuté (refusé ici) |

## 2. Contrôles transverses

| Contrôle | Résultat |
|---|---|
| Aucun secret en dur (dépôt + tests) | conforme ; valeurs de `.env.example` présentes nulle part ailleurs |
| `.env` ignoré, `.env.example` présent | conforme |
| Un Dockerfile multi-stage par service | 5/5 |
| Timeout explicite sur tout appel réseau | navigateur → gateway 20 s (`AbortSignal.timeout`) ; gateway → passport connexion 2 s, réponse 15 s ; passport → trace deadline 2 s ; passport → compliance connexion 2 s, lecture 3 s ; JDBC 5 s (Hikari) ×3 ; export Zipkin connexion 1 s, lecture 10 s ×4 ; healthchecks `timeout: 3s`. Trois manquaient, corrigés pendant l'audit (D57) |
| OpenAPI synchronisé | 15/15 opérations, 0 écart |
| WSDL généré depuis le XSD | oui, servi par le conteneur |
| Deadline gRPC | oui, 2 s |
| README testé | oui (bloc d'exemples exécuté ; lancement et scripts exécutés) |
| Rapport 8 à 10 pages | **absent** |
| Présentation vérifiée | **absente** |
| Collection Postman | présente ; newman sur Docker : 41 requêtes, 85 assertions, 0 échec |
| Fiche sujet | 4 rubriques présentes ; tient sur 2 pages (l'énoncé dit 1 page) |
| Livrables de l'énoncé | dépôt Git **à créer** ; README, contrats, collection : présents ; rapport et soutenance : **à faire** |

## 3. Écarts corrigés pendant l'audit

1. compliance-service inexistant : réalisé (contract-first, 17 tests, Dockerfile), ce qui débloque `docker compose up`.
2. `certificateId` : longueur minimale alignée entre REST, OpenAPI et XSD.
3. Healthcheck du frontend en échec dans Docker (IPv6 Alpine).
4. Corps JSON accentués cassés sous Git Bash (scripts de démo).
5. Trois timeouts implicites (navigateur, JDBC, Zipkin).
6. README incomplet : schéma, prérequis, exemples testés.

## 4. Notes estimées

| Critère | Barème | Aujourd'hui | Après phases 11 à 14 |
|---|---|---|---|
| 1. Conception | 3 | 3 | 3 |
| 2. REST | 3 | 3 | 3 |
| 3. gRPC | 2,5 | 2,5 | 2,5 |
| 4. SOAP | 2,5 | 2,5 | 2,5 |
| 5. Docker | 3 | 3 | 3 |
| 6. Cloud-native + résilience | 3 | 3 | 3 |
| 7. Qualité + tests | 1,5 | 0,75 (pas d'historique Git) | 1,5 |
| 8. Documentation + soutenance | 1,5 | 0,5 (ni rapport ni présentation) | 1,5 si la démo est fluide |
| Sous-total | 20 | 18,25 | 20 |
| Bonus (3 démontrés sur 4) | +2 max | +1,5 environ | +2 si la CI est verte |
| **Note estimée (plafonnée à 20)** | | **19,75** | **20** |

La note est individuelle : historique Git de chaque membre et réponses aux questions.

## 5. Risques pour la démonstration

| Risque | Effet | Parade |
|---|---|---|
| Premier build à froid long (images et dépendances à télécharger) | démo en retard | construire la veille ; le jour J, `docker compose up -d` (sans `--build`) : 8/8 healthy en environ 70 s |
| Réseau de la salle coupé | build impossible | images déjà construites sur le PC de démo |
| Disjoncteur dans un état inattendu (scripts lancés juste avant) | « CLOSED » attendu mais HALF_OPEN | `docker compose restart passport-service && docker compose up -d --wait passport-service` avant la démo de panne (vérifié : healthy en 16 s, disjoncteur CLOSED) |
| Premier repli lent dans Docker (9,7 s) | silence pendant la démo | l'annoncer : 3 tentatives × timeout de connexion 2 s, puis replis immédiats (OPEN) |
| Lot falsifié par `tamper.sql` réutilisé pour le rappel | rappel refusé (409, D34) | rappeler un autre lot ; expliquer la règle |
| Code de lot déjà existant (409) | création refusée | les scripts génèrent un code unique ; à la main, changer le numéro |
| Port 3000, 8080 ou 9411 occupé | conteneur non démarré | `netstat -ano | findstr :8080` avant la démo |
| Jeton expiré (60 min) | 401 au milieu de la démo | se reconnecter juste avant |
| Docker Desktop arrêté / WSL non démarré | aucune commande | lancer Docker Desktop 5 min avant, attendre « Engine running » |

## 6. Checklist de répétition

### Veille (Fedi et Arij, sur le PC de démonstration)
```bash
git pull                                   # version finale
cp .env.example .env                       # si absent
docker compose down -v && docker compose up --build -d
docker compose ps                          # 8 × healthy
mvn test                                   # 175 tests verts (Docker démarré)
cd frontend && npm ci && npm test && cd ..
export DEMO_MANUFACTURER_PASSWORD=Manufacturer-Demo-2026 DEMO_AUDITOR_PASSWORD=Auditor-Demo-2026
scripts/smoke-test.sh                      # « 41 OK, 0 ÉCHEC »
scripts/demo-integrite.sh && scripts/api-scenarios.sh
docker compose restart passport-service && docker compose up -d --wait passport-service && scripts/demo-panne.sh
docker compose down -v && docker compose up -d   # repartir d'une base propre pour le jour J
```

### Jour J, 10 minutes avant
1. Docker Desktop démarré, `docker compose ps` : 8 × healthy.
2. Onglets ouverts : http://localhost:3000, http://localhost:9411, terminal Git Bash à la racine.
3. `docker compose restart passport-service && docker compose up -d --wait passport-service` (disjoncteur neuf, environ 16 s).
4. Arij : démo 1 (connexion, lot, opérations, timeline) et démo 2 (`tamper.sql` puis « Vérifier l'intégrité » en rouge).
5. Fedi : démo 3 (QR → page publique) et démo 4 (`docker compose stop compliance-service`, repli, OPEN dans `/actuator/circuitbreakers`, `start`).
6. Fedi / Arij : démo 5, la trace dans Zipkin (bouton « Run Query », service api-gateway).

### Plan B
- Captures `frontend/docs/captures/` et sorties réelles de `notes-difficultes.md` (smoke-test, demo-panne, Zipkin).
- Si un service ne démarre pas : `docker compose logs --tail 50 <service>`, puis `docker compose up -d <service>`.
- Si Docker est inutilisable : présenter les sorties enregistrées et `mvn test` (tests d'intégration par style).

## 7. Reste à faire (par ordre d'impact sur la note)
1. Phase 14 : dépôt Git, branches `feat/partie-a` et `feat/partie-b`, commits réguliers des deux membres (critère 7 et note individuelle).
2. Phase 11 : rapport PDF (critère 8 ; outils pandoc / weasyprint à installer).
3. Phase 12 : présentation PPTX + PDF de secours (critère 8).
4. Premier push GitHub : CI verte et badge (bonus), `docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:latest`.
5. Phase 13 : FAQ de soutenance A et B.
6. Équilibre A/B : lignes 5 215 / 5 071 (2,8 %), tests exécutés 91 / 110 (19 %) : rééquilibrer si l'écart sur les tests reste au-delà de 10 %.
