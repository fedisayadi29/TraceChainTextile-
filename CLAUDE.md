# TraceChain Textile : cadre permanent du projet

## Objectif
Livrer pour un mini-projet noté sur 20 (objectif 20/20 + bonus) : (A) code complet,
(B) rapport PDF 8-10 pages, (C) présentation PPTX de soutenance, (D) deux ZIP équilibrés
(A = Fedi Sayadi, B = Arij Nasr).

## Règles de conduite (toujours valables)
- Tu vérifies chaque étape par des commandes RÉELLEMENT exécutées et tu montres leur sortie.
  Jamais "ça devrait marcher". Jamais de commande prétendue exécutée.
- Outil indisponible : dis-le et donne la commande de vérification manuelle.
- Tu n'exécutes que la phase demandée, puis tu mets à jour PROGRESS.md et tu t'arrêtes.
- Pas de placeholder, pas de TODO, pas de code mort, aucun secret en dur (tests inclus).
- Commentaires en français, noms de code en anglais. Choix ambigu : option la plus simple et
  robuste, notée dans docs/rapport/notes-choix.md (alimente le rapport).
- Fichiers de la partie A et de la partie B STRICTEMENT DISJOINTS (voir "Découpage").
- Chaque difficulté technique rencontrée est notée dans docs/rapport/notes-difficultes.md.

## Architecture FIGÉE (validée par l'enseignante)
passport-service (REST /api/v1, PostgreSQL passport-db), trace-service (gRPC, PostgreSQL
trace-db), compliance-service (SOAP contract-first, H2 sur volume), api-gateway (Spring Cloud
Gateway, JWT), frontend React (Vite + nginx). Appels inter-services : passport->trace en gRPC,
passport->compliance en SOAP via WebServiceTemplate protégé par circuit breaker + repli.

## Stack imposée : Java 21 + Spring Boot 4.1.2
- Tout tourne dans Docker : la machine hôte n'a besoin QUE de Docker. Dockerfiles multi-stage
  (maven:3-eclipse-temurin-21 -> eclipse-temurin:21-jre-alpine), utilisateur non-root.
- Spring Boot 4.1.2 (Spring Framework 7), Java 21, Maven, jakarta.*.
- Boot 4 diffère de Boot 3 : starters modulaires (Flyway, Actuator, tests ont des starters
  dédiés), Jackson 3 (tools.jackson), Testcontainers 2.x, springdoc 3.x, Spring Web Services
  5.x, Spring Cloud 2025.1.x (Gateway WebFlux : vérifie le nom exact du starter).
- gRPC : support officiel Spring gRPC de Boot 4.1 (auto-configuration serveur/client,
  @GrpcAdvice pour mapper les exceptions en Status). PAS net.devh (incompatible Boot 4).
- Résilience : Resilience4j. Vérifie la compatibilité avec Boot 4 ; sinon utilise
  resilience4j-circuitbreaker et resilience4j-retry (modules cœur) via un @Configuration, et
  note-le.
- RÈGLE ABSOLUE : ne devine JAMAIS un nom d'artefact ni une version. Chaque dépendance est
  vérifiée par un build réel (mvn dependency:resolve puis mvn test). Dépendance introuvable :
  cherche l'équivalent correct, corrige, note dans notes-difficultes.md.
- Note pour le rapport : l'énoncé écrit Java 17 / Boot 3.3.x comme exigence minimale ; nous
  utilisons Java 21 / Boot 4.1.2 (plus récent) et justifions ce choix.

## Grille de notation à maximiser (niveau "complet" partout)
1 Conception (3) · 2 REST (3) · 3 gRPC (2,5) · 4 SOAP (2,5) · 5 Docker (3) · 6 Cloud-native +
résilience (3) · 7 Qualité + tests (1,5) · 8 Documentation + soutenance (1,5).
Bonus (+2, DÉMONTRÉS) : JWT sur la gateway, Testcontainers, traçage distribué (Micrometer +
OpenTelemetry + Zipkin), CI GitHub Actions. Les 4 sont à implémenter.
Une matrice "critère -> fichiers preuves -> démonstration en soutenance -> propriétaire" vit
dans docs/MATRICE_GRILLE.md et est mise à jour à chaque phase.

## Spécification fonctionnelle

### passport-service (REST /api/v1) [A]
Entités : Product(id, reference, name, composition, createdAt), Lot(id, lotCode unique,
productId, quantity, originCountry, status{IN_PRODUCTION,SHIPPED,RECALLED}), Passport(id,
lotId, qrPayload, generatedAt), Recall(id, lotId, reason, createdAt).
Endpoints : POST/GET/PUT/DELETE /api/v1/products (GET paginé page,size,sort) ;
POST/GET /api/v1/lots, GET /api/v1/lots/{id} ;
POST /api/v1/lots/{id}/operations (WEAVING, DYEING, SEWING, QUALITY_CHECK, SHIPPING ;
certificateId optionnel ; si présent : appel SOAP VerifyCertificate, puis gRPC RecordEvent ;
réponse 201 + Location) ;
GET /api/v1/lots/{id}/timeline (gRPC GetHistory, streaming consommé puis agrégé) ;
GET /api/v1/lots/{id}/integrity (gRPC VerifyChain) ;
GET /api/v1/lots/{id}/passport et /passport/qr (image/png, ZXing) ;
POST /api/v1/lots/{id}/recall (crée Recall, lot -> RECALLED, événement RECALL dans la chaîne) ;
GET /api/v1/public/passport/{lotCode} (lecture seule, public via la gateway).
Règles : codes HTTP justes (201, 204, 400, 404, 409, 422, 503, 504), validation Jakarta,
@RestControllerAdvice -> ProblemDetail (RFC 7807), springdoc-openapi (/v3/api-docs + Swagger UI),
DTO + MapStruct (jamais d'entité JPA exposée), Flyway, seed de démo (3 produits, 4 lots,
opérations).
Résilience : timeouts explicites (connect 2 s, read 3 s) ; CircuitBreaker + Retry (backoff
exponentiel) sur l'appel SOAP ; repli : opération enregistrée avec le flag
CERTIFICATE_UNVERIFIED, pas d'erreur 500. gRPC : deadline 2 s (withDeadlineAfter).
Mapping Status gRPC -> HTTP : NOT_FOUND 404, INVALID_ARGUMENT 400, DEADLINE_EXCEEDED 504,
UNAVAILABLE 503.

### compliance-service (SOAP contract-first) [A]
Ordre strict : 1) écrire compliance.xsd, 2) générer les classes JAXB (plugin Maven),
3) exposer le WSDL via DefaultWsdl11Definition (/ws/compliance.wsdl), 4) endpoints.
Opérations : VerifyCertificate(certificateId) -> {valid, issuer, expiryDate} ;
GetSupplierDeclaration(supplierId) -> {supplierName, country, declaredMaterials,
declarationDate}. SOAP Faults : CertificateExpiredFault et CertificateNotFoundFault
(SoapFaultMappingExceptionResolver). H2 fichier sur volume Docker, seed avec certificats
valides, expirés, inconnus. Variable COMPLIANCE_LATENCY_MS pour simuler la lenteur.

### trace-service (gRPC) [B]
contracts/grpc/trace/v1/trace.proto (package tracechain.trace.v1) : RecordEvent (unaire),
GetHistory (streaming serveur de TraceEvent), VerifyChain (unaire).
Événement : eventId, lotId, type, payload, timestamp, previousHash, hash.
hash = SHA256(previousHash + lotId + type + payload + timestamp), premier maillon
previousHash = "GENESIS". Écriture sérialisée par lot (transaction + verrou) pour garantir la
chaîne en cas de concurrence.
Statuts : INVALID_ARGUMENT, NOT_FOUND, FAILED_PRECONDITION (chaîne déjà corrompue), INTERNAL.
VerifyChain renvoie valid + indice du premier maillon corrompu.
Évolution du contrat : champs reserved, politique de versionnement v1 -> v2 documentée, champs
optionnels. Flyway pour trace-db. Intercepteur serveur pour les logs.
scripts/tamper.sql altère un maillon pour démontrer la détection de fraude.

### api-gateway [B]
Spring Cloud Gateway WebFlux. Routes : /api/v1/** -> passport-service ; /public/passport/** ->
passport (sans JWT) ; /auth/token. JWT HS256 (secret JWT_SECRET en variable d'environnement),
rôles MANUFACTURER (écriture) et AUDITOR (lecture + intégrité), CORS configurable, 401/403 en
ProblemDetail JSON, sans état, sans base. Utilisateurs de démo via variables d'environnement
(mots de passe bcrypt). Propagation de l'en-tête de trace.

### frontend [B]
React + Vite + TypeScript, nginx (multi-stage). Pages : login, produits/lots, ajout
d'opérations, timeline avec bouton "Vérifier l'intégrité" (badge vert/rouge), rappel de lot,
page publique du passeport (sans login, via QR). Appelle UNIQUEMENT la gateway. Gestion des
erreurs et du chargement. Design sobre, pas de lib lourde.

## Exigences transverses
- Docker : un Dockerfile multi-stage par service, .dockerignore, images légères. Compose :
  réseau dédié, volumes nommés, healthchecks (pg_isready, /actuator/health), depends_on
  condition: service_healthy, restart policy. `docker compose up --build` démarre TOUT en une
  commande.
- Compose réparti en compose/compose.part-a.yml et compose/compose.part-b.yml, assemblés par
  `include:` dans docker-compose.yml racine, OU par COMPOSE_FILE dans .env.example si `include`
  pose problème pour le réseau partagé. Valider avec `docker compose config` et choisir la
  solution qui fonctionne, en gardant UNE seule commande de lancement.
- Config : tout par variables d'environnement via .env ; .env.example commité ; .env ignoré.
- Cloud-native : sans état, logs stdout, Actuator (health, info, prometheus), DNS Compose.
- Traçage : Micrometer Tracing + OpenTelemetry vers Zipkin ; un traceId unique sur le parcours
  gateway -> passport -> trace/compliance.
- Tests : unitaires (JUnit 5 + Mockito) sur la logique métier ; intégration par style (REST :
  MockMvc ou Testcontainers PostgreSQL ; gRPC : serveur in-process ; SOAP :
  MockWebServiceClient ou SpringBootTest) ; tous verts avec `mvn test`.
- Qualité : couches controller/service/repository/mapper/dto.

## Découpage en 2 ZIP équilibrés (fichiers disjoints)
Socle commun (identique dans les 2 ZIP, commité par A en premier) : contracts/ (grpc, soap,
openapi, README.md), pom.xml parent, .gitignore, .env.example, docker-compose.yml racine,
CLAUDE.md, PROGRESS.md, docs/sujet/, docs/MATRICE_GRILLE.md.
ZIP A (tracechain-partie-A-Fedi.zip) : passport-service/, compliance-service/,
compose/compose.part-a.yml, postman/, scripts/demo-panne.sh, docs/presentation/ (pptx, pdf de
secours, build_pptx, PLAN_DEMO.md, assets/), docs/rapport/sections/ chapitres 1, 2, 4, 6,
docs/GIT_WORKFLOW_A.md, docs/FAQ_SOUTENANCE_A.md.
ZIP B (tracechain-partie-B-Arij.zip) : trace-service/, api-gateway/, frontend/,
compose/compose.part-b.yml (trace-db, trace-service, api-gateway, frontend, zipkin),
.github/workflows/ci.yml, scripts/tamper.sql, scripts/demo-integrite.sh, README.md racine,
docs/rapport/ chapitres 3, 5, 7, 8 + en-tête + build-report.sh + PDF final,
docs/GIT_WORKFLOW_B.md, docs/FAQ_SOUTENANCE_B.md.
Chaque ZIP compile et teste SEUL (stubs/mocks de l'autre partie). Chaque service a son
README.md. Après fusion (copie sans écrasement), `docker compose up --build` démarre tout.
Mesure d'équilibre en fin de projet : par personne, lignes de code (hors généré), fichiers,
tests, commits, pages de rapport, slides. Écart > 10 % : redistribuer des tâches.

## Rapport PDF : 8 à 10 pages (A4, 11 pt, marges 2,5 cm, pandoc + weasyprint/LaTeX)
Source docs/rapport/sections/, assemblage docs/rapport/build-report.sh ->
docs/rapport/Rapport_TraceChain.pdf, pages vérifiées avec pdfinfo (8 à 10).
Page de garde + sommaire ; Ch.1 [A] problème métier, DPP, export textile (0,75 p) ;
Ch.2 [A] découpage en services + schéma (1 p) ; Ch.3 [B] justification REST/gRPC/SOAP et choix
Java 21 + Boot 4.1.2 face à l'énoncé (1,25 p) ; Ch.4 [A] REST et SOAP : contrats, erreurs,
contract-first (1,5 p) ; Ch.5 [B] gRPC : proto, streaming, hachage chaîné (1,25 p) ;
Ch.6 [A] résilience et démonstration de panne (1 p) ; Ch.7 [B] Docker, Compose, cloud-native,
JWT, traçage, CI (1,25 p) ; Ch.8 [B] tests, difficultés (dont migration Boot 4), limites,
pistes (1 p) + paragraphe [A] contribution de chacun (0,25 p).
2 à 3 schémas (Mermaid -> PNG/SVG), un tableau récapitulatif des protocoles, extraits réels de
logs (panne simulée, détection de fraude). Aucun chiffre inventé.

## Présentation PPTX [A] : 15 minutes + démo, puis 10 min de questions individuelles
13 slides maximum, 16:9, générées par script (python-pptx ou pptxgenjs), PDF de secours,
notes du présentateur sur chaque slide (80-120 mots, minutage, orateur), design sobre (bleu
foncé + un accent, 2 polices, 6 lignes max par slide, corps >= 20 pt, un visuel par slide),
schémas issus du rapport, chiffres uniquement réels.
Plan : 1 Titre [Fedi] · 2 Problème [Fedi] · 3 Solution + 4 fonctionnalités [Fedi] ·
4 Architecture [Fedi] · 5 Pourquoi REST/gRPC/SOAP [Fedi] · 6 REST + SOAP [Fedi] ·
7 Résilience [Fedi] · 8 gRPC [Arij] · 9 Journal haché + fraude [Arij] · 10 Sécurité JWT [Arij] ·
11 Docker et cloud-native [Arij] · 12 Qualité, CI, Zipkin [Arij] · 13 Bilan [Arij].
~8 min de slides + ~7 min de démo live. Démo (PLAN_DEMO.md) : 1 [Arij] login JWT, création de
lot, opérations, timeline ; 2 [Arij] tamper.sql puis "Vérifier l'intégrité" -> badge rouge ;
3 [Fedi] QR -> page publique ; 4 [Fedi] docker compose stop compliance-service -> repli
CERTIFICATE_UNVERIFIED, circuit breaker ouvert dans Actuator, redémarrage ;
5 [Fedi/Arij] trace dans Zipkin. PLAN B : captures + vidéo dans assets/backup/.
Contrôle visuel obligatoire : pptx -> pdf (libreoffice --headless) -> images (pdftoppm),
inspection de chaque slide (pas de débordement, contraste, alignement), correction.

## Git
docs/GIT_WORKFLOW_A.md et _B.md : commandes (clone, branches feat/partie-a et feat/partie-b,
merge sans conflit, socle commun commité par A en premier) et EXACTEMENT 18 commits atomiques
chacun, Conventional Commits, avec la liste exacte des fichiers à `git add` et des jours
conseillés sur 2 à 3 semaines (A : 2 commits concernent la présentation). Aucun faux historique
automatisé : nous faisons les commits nous-mêmes.

## Phases (numérotation du projet)
1 Socle commun · 2 [A] compliance SOAP · 3 [B] trace gRPC · 4 [A] passport partie 1 ·
5 [B] gateway JWT · 6 [A] passport partie 2 · 7 [B] frontend · 8 [A] Docker/Postman/panne ·
9 [B] Compose B/Zipkin/CI/Testcontainers · 10 intégration bout en bout · 11 rapport ·
12 présentation · 13 README + FAQ · 14 packaging + Git · 15 audit final.
