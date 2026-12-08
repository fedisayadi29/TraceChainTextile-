# Notes de choix (alimentent le rapport)

Chaque entrée : contexte, choix retenu (option la plus simple et robuste), justification.

## Phase 1 : socle commun (2026-12-01)

### C1. Versions de la pile
- **Spring Boot 4.1.2**, Java 21. Le support gRPC officiel est intégré à Boot 4.1
  (`spring-boot-starter-grpc-server` / `-client`, spring-grpc 1.1.2, grpc-java 1.84.1,
  protobuf 4.36.2), d'où l'abandon de net.devh, incompatible avec Boot 4.
- **Spring Cloud 2025.1.5** plutôt que 2026.0.0 : 2026.0.0 est construit sur Boot 4.2.0, alors
  que la ligne 2025.1 déclare explicitement Boot `4.0.x` et `4.1.x` comme compatibles.
- **springdoc 3.1.1** : la ligne 3.1 est construite sur Boot 4.1.0 (la 3.2 cible Boot 4.2).
- **Resilience4j 2.4.0** avec le module officiel `resilience4j-spring-boot4` (pas besoin du
  repli « modules cœur + @Configuration » prévu dans le cadre).
- **MapStruct 1.6.3** (dernière stable ; 1.7 n'existe qu'en Beta), **ZXing 3.5.4**,
  **jaxb-maven-plugin 4.0.16** (`org.jvnet.jaxb`, JAXB 4 / jakarta).
- **PostgreSQL 17-alpine** : version majeure stable, chemin de données classique
  `/var/lib/postgresql/data` ; tag vérifié sur Docker Hub.

### C2. Un seul pom parent, modules activés par présence de dossier
Le pom parent n'énumère pas les modules en dur : un profil par service s'active si
`<service>/pom.xml` existe. Le ZIP A (sans trace-service ni api-gateway) et le ZIP B compilent
ainsi chacun seul, et la fusion des deux active automatiquement les quatre modules. Vérifié sur
une copie jetable : avec un seul dossier `passport-service/`, le réacteur ne construit que ce
module.

### C3. Assemblage Compose par `include:`
`docker-compose.yml` inclut `compose/compose.part-a.yml` et `compose/compose.part-b.yml`. Les
deux parties déclarent le même réseau `tracechain` avec le nom explicite `tracechain-net` ; la
validation `docker compose config` accepte cette double déclaration identique et les
dépendances entre fichiers (api-gateway → passport-service). Préféré à `COMPOSE_FILE` dans
`.env`, qui aurait rendu la liste des fichiers dépendante d'un séparateur de chemins propre à
l'OS. Le contexte de build est la racine du dépôt (`context: ..`), car chaque service doit
lire `contracts/` et le pom parent.

### C4. Démarrage tolérant aux pannes
`passport-service` ne dépend au démarrage que de `passport-db`. Il ne dépend ni de
trace-service ni de compliance-service : ces appels sont protégés par deadline, timeouts et
repli, donc le service doit démarrer et répondre même s'ils sont absents. L'ordre de démarrage
reste démontré par les dépendances base → service → gateway → frontend.

### C5. Fautes SOAP déclarées dans le WSDL
Spring WS (`DefaultWsdl11Definition`) associe un élément `<Operation>Fault` à l'opération
correspondante dans le WSDL. Le XSD définit donc `VerifyCertificateFault` et
`GetSupplierDeclarationFault` (type commun `ComplianceFaultDetail`, champ `code`). Les deux
fautes métier du sujet deviennent les codes `CERTIFICATE_EXPIRED` et `CERTIFICATE_NOT_FOUND`,
levées par les exceptions `CertificateExpiredFault` et `CertificateNotFoundFault`. Un nom
d'élément `CertificateExpiredFault` aurait créé une opération fantôme « CertificateExpired »
dans le WSDL.
`valid = false` est réservé à un certificat connu, non expiré, mais révoqué.

### C6. Codes HTTP
- 409 : conflit d'état (référence ou lotCode déjà utilisé, lot déjà rappelé, opération sur un
  lot rappelé, suppression d'un produit qui a des lots).
- 422 : requête bien formée refusée par une règle métier (produit inexistant à la création
  d'un lot, certificat expiré ou inconnu selon la faute SOAP).
- `POST /lots/{id}/operations` renvoie `Location: /api/v1/lots/{id}/timeline` : l'opération
  vit dans la chaîne du trace-service, et la timeline est la ressource qui la contient.

### C7. Identifiants
`groupId` `com.tracechain` ; identifiants REST numériques (`int64`, lisibles en démo) ;
`lot_id` en `string` dans le proto pour ne pas lier le contrat gRPC au type de clé du
passport-service ; `event_id` en UUID.

### C8. Historique vide
`GetHistory` et `VerifyChain` renvoient `NOT_FOUND` pour un lot sans événement (contrat gRPC
strict). Le passport-service, qui sait que le lot existe, traduit ce cas en timeline vide (200)
et non en 404.

### C9. Ports publiés
Seuls `frontend` (3000), `api-gateway` (8080) et `zipkin` (9411) sont publiés. Les services
métier et les bases ne sont joignables que sur le réseau interne ; pour l'état du circuit
breaker en démo : `docker compose exec passport-service wget -qO- localhost:8081/actuator/circuitbreakers`.
trace-service expose l'Actuator sur un port HTTP distinct (8082) du port gRPC (9090).

### C10. Configuration et secrets
Les noms de variables sont propres au projet (`ZIPKIN_ENDPOINT`, `TRACE_GRPC_HOST`…) et sont
reliés aux propriétés Spring dans chaque `application.yml` : le contrat de configuration ne
dépend pas des noms de propriétés de Boot 4. `.env.example` contient des valeurs de
démonstration publiques (mots de passe `*-demo-local`, secret JWT aléatoire, hachages bcrypt
générés par `BCryptPasswordEncoder`) pour que `cp .env.example .env && docker compose up --build`
suffise sur une machine neuve ; `.env` est ignoré par Git. Les variables obligatoires utilisent
`${VAR:?message}` : un `.env` oublié produit un message explicite.

### C11. Contrat OpenAPI de conception
`contracts/openapi/passport-v1.yaml` (OpenAPI 3.1) est écrit avant le code (design-first) ;
springdoc publiera la spécification d'exécution sur `/v3/api-docs`, qui sera comparée à ce
fichier.

### C12. Route publique du passeport
La page publique du frontend est `/p/{lotCode}` (URL encodée dans le QR code), pour ne pas
entrer en collision avec la route `/public/passport/**` de la gateway.

## Phase 3 : trace-service gRPC (2026-12-01)

### C13. Sérialisation des écritures par une ligne de tête verrouillée
Table `lot_chain` (une ligne par lot). L'ajout d'un maillon s'exécute dans **une seule
transaction** : `INSERT ... ON CONFLICT DO NOTHING` (crée la tête si besoin), puis
`SELECT ... FOR UPDATE` sur la tête, puis insertion du maillon et mise à jour de la tête.
Le verrou vit en base et non dans la JVM : le service reste sans état, et plusieurs instances
resteraient correctes. Alternative écartée : `pg_advisory_xact_lock`, moins lisible et sans
trace persistante du dernier maillon. Une contrainte unique `(lot_id, sequence)` sert de filet
de sécurité.

### C14. Vérification complète avant chaque ajout
Avant d'ajouter un maillon, toute la chaîne du lot est recalculée. Le coût est O(n) par
écriture, négligeable pour quelques dizaines d'opérations par lot. En échange, on ne chaîne
jamais sur un maillon falsifié : l'ajout est refusé en `FAILED_PRECONDITION`. La tête de
chaîne permet aussi de détecter la suppression des **derniers** maillons, invisible au seul
recalcul des hachages.

### C15. Payload normalisé avant hachage
Le payload doit être un objet JSON ; il est réécrit sous forme compacte (Jackson 3) avant
d'être haché et stocké. Deux écritures équivalentes du même JSON donnent ainsi le même hachage.
Limite : 4 096 caractères (colonne `VARCHAR(4096)`), paramétrable par `trace.payload-max-length`.

### C16. Horodatage tronqué à la milliseconde
L'horodatage fait partie du hachage. Il est tronqué à la milliseconde et formaté avec un
motif fixe (`uuuu-MM-dd'T'HH:mm:ss.SSS'Z'`), car `DateTimeFormatter.ISO_INSTANT` omettrait les
décimales nulles. Le même instant donne ainsi toujours la même chaîne, quelle que soit la
précision de stockage.

### C17. Ports et Actuator
gRPC sur Netty (port 9090, mode servlet désactivé par défaut dans Boot 4.1) ; Actuator sur un
Tomcat séparé (port 8082) pour garder un healthcheck HTTP homogène avec les autres services.
La réflexion serveur gRPC (active par défaut) permet `grpcurl list/describe` sans fichier .proto.

### C18. Tests sur un vrai PostgreSQL sans Docker
Les tests d'intégration utilisent PostgreSQL 17 embarqué (zonky `embedded-postgres` 2.2.3,
binaires 17.12.0, même version majeure que l'image `postgres:17-alpine`) plutôt que H2. Le
verrou `FOR UPDATE` et `ON CONFLICT` sont ainsi testés sur le moteur réel, et `mvn test`
passe sur un poste sans Docker. Un test Testcontainers rejoue le scénario sur l'image Docker
de production et s'exécute en CI (ignoré sans Docker).

### C19. Image Docker sans exécution des tests
Le Dockerfile ne fait que packager (`-DskipTests`) : les tests s'exécutent en CI, et l'image
reste reproductible sans démarrer de base pendant le build. Le contexte de build est la racine
du dépôt (pom parent + `contracts/`) ; les exclusions sont dans `trace-service/Dockerfile.dockerignore`,
que BuildKit associe automatiquement au Dockerfile.

### C20. Ordre de l'intercepteur de logs
`LoggingServerInterceptor` porte `@Order(0)` pour s'exécuter à l'extérieur de l'intercepteur
de gestion des exceptions de Spring gRPC (ordre 1). Voir D12.

## Phase 4 : passport-service, domaine REST (2026-12-01)

### C21. 422 ou 409 à la création d'un lot
Produit référencé inexistant : **422**. Le corps est syntaxiquement valide mais viole une
règle métier, et 404 désignerait à tort la ressource de l'URI (`/lots`). Code de lot déjà
utilisé : **409** (conflit avec l'état existant). Le produit est contrôlé avant le doublon.
Une violation de contrainte d'unicité qui passerait le contrôle applicatif (requêtes
simultanées) est traduite en 409 par le `@RestControllerAdvice`, jamais en 500.

### C22. Suppression d'un produit qui possède des lots : 409
La traçabilité interdit de supprimer un produit dont des lots existent ; la contrainte de clé
étrangère est doublée d'un contrôle applicatif avec un message explicite.

### C23. Pagination : DTO dédié et tri par liste blanche
`ProductPage` / `LotPage` (`content` + `page`) plutôt que l'objet `Page` de Spring Data : format
stable et documenté, indépendant de la bibliothèque. Paramètres `page`/`size`/`sort` validés par
contraintes Jakarta sur les méthodes du contrôleur (validation native de Spring MVC 7). Le champ
de tri est vérifié par liste blanche : un champ inconnu ou interne donne 400 au lieu d'une
erreur JPA.

### C24. `Location` relative
`Location: /api/v1/products/4` (uri-reference) plutôt qu'une URL absolue construite depuis la
requête : derrière l'api-gateway, l'hôte vu par le service n'est pas l'hôte public.

### C25. Messages de validation explicites et en français
Chaque contrainte porte son message : la réponse ne dépend ni de la locale de la JVM (différente
entre le poste et le conteneur) ni des messages par défaut d'Hibernate Validator.
`reference` utilise `@NotNull` + `@Pattern` (et non `@NotBlank`), le motif refusant déjà les
valeurs vides ; cela évite aussi un `minLength: 1` parasite dans la spécification générée.

### C26. Horodatages à la microseconde
Les dates de création sont tronquées à la microseconde, précision de
`TIMESTAMP WITH TIME ZONE` : la valeur renvoyée à la création est identique à celle relue ensuite.

### C27. Entités Passport et Recall créées dès la phase 4
Tables et entités sont en place (validées par Hibernate au démarrage, `ddl-auto: validate`) ;
leurs dépôts et endpoints arrivent en phase 6 avec leur logique (QR code, rappel).

### C28. Jeu de démonstration dans une migration Flyway
`V2__seed_demo_data.sql` : 3 produits et 4 lots fictifs, présents dès le premier démarrage
(démo et tests d'intégration). Les opérations de ces lots seront créées dans le trace-service
(chaîne hachée) lors de l'intégration.

### C29. Contrat OpenAPI synchronisé par comparaison automatique
La spécification générée par springdoc (exportée par un test) est comparée au contrat du dépôt
par un outil fondé sur swagger-parser. Pour que la comparaison soit significative :
`springdoc.override-with-generic-response: false` (chaque opération déclare ses propres
réponses d'erreur), `default-produces-media-type: application/json`, `@Schema(enumAsRef = true)`
sur `LotStatus`, `operationId` du contrat sur chaque méthode. Les écarts ont été résolus du côté
qui reflète la réalité (voir D17).

## Phase 5 : api-gateway (2026-12-01)

### C30. Règles d'accès centralisées et testables
Toutes les règles méthode + chemin → niveau d'accès (PUBLIC, READ, WRITE, DENY) sont dans une
classe pure, `AccessPolicy`, appliquée par un `ReactiveAuthorizationManager` unique. Les règles
se lisent en un seul endroit et sont testées unitairement (27 cas) sans démarrer de serveur.
Tout chemin non listé est refusé (liste blanche). Sans authentification, un refus devient 401 ;
avec authentification, 403.

### C31. Émission des jetons dans la gateway
`POST /auth/token` est servi par la gateway elle-même (pas de serveur d'autorisation séparé),
contre des comptes de démonstration définis par variables d'environnement avec hachages
bcrypt : la gateway reste sans état et sans base. Jeton HS256 signé par `NimbusJwtEncoder`,
validé par le resource server de Spring Security (signature, émetteur, présence et validité de
`exp`, tolérance d'horloge de 5 s). Le calcul bcrypt s'exécute hors de la boucle d'événements
(`boundedElastic`), et un identifiant inconnu déclenche aussi une comparaison bcrypt (pas de
fuite par le temps de réponse).

### C32. Secret JWT : base64, 256 bits minimum, refus au démarrage
`JWT_SECRET` est décodé en base64 et doit faire au moins 32 octets (exigence HS256, RFC 7518).
Un secret trop court ou mal encodé empêche le démarrage avec un message explicite, plutôt que
des jetons faibles.

### C33. Réponses 401/403 et en-tête WWW-Authenticate
ProblemDetail écrit directement par le point d'entrée et le gestionnaire de refus de Spring
Security, car ils agissent avant tout contrôleur. Le 401 porte `WWW-Authenticate: Bearer`, avec
`error="invalid_token"` si un jeton invalide ou expiré a été présenté (RFC 6750). Le détail
distingue jeton absent, invalide ou expiré.

### C34. CORS sans identifiants
Origines autorisées lues dans `CORS_ALLOWED_ORIGINS` ; `allowCredentials=false`, car le jeton
circule dans l'en-tête `Authorization` et non dans un cookie. Les en-têtes `Location` et
`X-Request-Id` sont exposés au frontend.

### C35. Corrélation et traçage
Un `WebFilter` garantit un `X-Request-Id` (repris s'il est bien formé, sinon généré), le transmet
au service amont, le renvoie au client et journalise chaque requête. Les en-têtes W3C
`traceparent` sont transmis tels quels (vérifié par test) ; Micrometer Tracing + OpenTelemetry
s'y brancheront en phase 9.

### C36. Timeouts gateway → passport-service
`connect-timeout` 2 s et `response-timeout` 15 s (variables `GATEWAY_CONNECT_TIMEOUT_MS`,
`GATEWAY_RESPONSE_TIMEOUT`). 15 s laisse au passport-service le temps d'épuiser ses propres
retries et timeouts SOAP et gRPC (phase 6) avant que la gateway n'abandonne.

### C37. Service amont simulé par le serveur HTTP du JDK
Les tests d'intégration utilisent `com.sun.net.httpserver.HttpServer` plutôt que WireMock ou
MockWebServer : aucune dépendance supplémentaire, aucun risque d'incompatibilité de version
(Jetty, OkHttp) avec Boot 4, et l'amont enregistre exactement ce que la gateway transmet
(chemin réécrit, `traceparent`, `X-Request-Id`, présence de `Authorization`).

### C38. Actuator de la gateway
`health` et `info` publics (sondes de Compose) ; `prometheus` réservé aux utilisateurs
authentifiés, car la gateway est le seul service publié sur l'hôte.

## Phase 6 : passport-service, appels inter-services (2026-12-01)

### C39. Resilience4j en programmatique, Retry autour du CircuitBreaker
Les décorateurs sont appliqués en code (`Retry.decorateSupplier(retry,
CircuitBreaker.decorateSupplier(cb, appel))`) plutôt que par annotations : pas d'AOP à
ajouter (le starter AOP de Boot 4 a été renommé `spring-boot-starter-aspectj`), et un ordre
explicite et lisible. Retry à l'extérieur : chaque tentative est comptée par le disjoncteur,
et un disjoncteur ouvert interrompt les tentatives restantes (`CallNotPermittedException`,
non rejouée). Les instances `compliance` sont configurées dans `application.yml` ; les
endpoints Actuator `circuitbreakers` et `retries` les exposent.

### C40. Erreur technique ou refus métier
Seules les erreurs techniques (`WebServiceIOException` : connexion refusée, timeout ;
`WebServiceTransportException` : HTTP 5xx ; faute SOAP sans détail) sont rejouées, comptées par
le disjoncteur et soumises au repli `CERTIFICATE_UNVERIFIED`. Un certificat expiré, inconnu ou
révoqué est une réponse fiable de l'organisme : 422, ni rejoué ni compté (rejouer ne changerait
rien, et l'organisme ne doit pas paraître « en panne »).

### C41. Le repli enregistre l'opération
En cas de panne du compliance-service, l'opération est enregistrée avec
`certificateStatus = CERTIFICATE_UNVERIFIED`, valeur écrite dans le payload haché de la chaîne :
la production n'est pas bloquée, et l'absence de vérification reste tracée de façon
infalsifiable (visible dans la timeline et le passeport public).

### C42. Appels distants hors transaction
Les appels SOAP et gRPC (jusqu'à environ 10 s cumulés : 3 tentatives de 3 s + backoff) se font
hors transaction : aucune connexion à la base n'est retenue pendant l'attente. Seules les
écritures locales courtes sont transactionnelles (`TransactionTemplate`).

### C43. Ordre des écritures du rappel
L'événement RECALL est d'abord ajouté à la chaîne ; si le trace-service échoue (503/504), rien
n'est modifié en base. Le cas inverse (chaîne écrite, base en échec) reste théoriquement
possible ; le lot resterait alors non rappelé et le rappel pourrait être rejoué. Une
transaction distribuée est jugée disproportionnée ici (limite documentée).

### C44. Statuts gRPC supplémentaires
En plus des quatre correspondances imposées : `FAILED_PRECONDITION` (chaîne déjà corrompue)
→ 409, et tout autre statut (`INTERNAL`, `UNKNOWN`...) → 502, car l'erreur vient de l'amont et non
du passport-service. Lot existant sans événement : timeline vide et chaîne valide (le
`NOT_FOUND` du trace-service n'est pas propagé ; voir C8).

### C45. Client SOAP sans le starter webservices
`spring-ws-core` + `jaxb-runtime` plutôt que `spring-boot-starter-webservices` : ce dernier
ajouterait un `MessageDispatcherServlet` serveur inutile dans le passport-service. Transport :
`JdkHttpClientMessageSender` (client HTTP du JDK, aucune dépendance supplémentaire), déclaré
comme bean pour que Spring l'initialise (voir D24).

### C46. Passeport et QR code
Le passeport est créé à la première consultation ; son `qrPayload` est
`PUBLIC_PASSPORT_BASE_URL/{lotCode}` (page publique du frontend). QR code ZXing 320×320 px,
correction d'erreur M. La vue publique ne publie que type, lieu, statut du certificat et date
de chaque étape : ni hachage, ni notes internes.

### C47. Tests d'intégration des appels inter-services
- gRPC : serveur in-process de Spring gRPC (`@AutoConfigureTestGrpcTransport`) qui publie un
  trace-service simulé (`FakeTraceService`), avec des modes de panne `UNAVAILABLE` et lent
  (deadline dépassée).
- SOAP : `MockWebServiceServer` (réponses valides, fautes avec détail, exceptions d'E/S), chaque
  requête étant validée contre `contracts/soap/compliance.xsd` ; plus un vrai serveur HTTP lent
  pour éprouver le vrai timeout de lecture (MockWebServiceServer remplace le transport et ne
  peut donc pas tester les timeouts).

## Phase 7 : frontend React (2026-12-01)

### C48. Pile minimale
React 19 + Vite 8 + TypeScript, sans bibliothèque de composants ni de routage : un routeur
d'une cinquantaine de lignes (`useSyncExternalStore` sur l'historique du navigateur) couvre les
cinq routes, et une feuille de style à variables CSS (un thème, bleu foncé + un accent).
Unique dépendance d'exécution ajoutée : `qrcode` (QR de la page publique). Bundle : 265 kB,
dont 83,7 kB gzip.

### C49. URL de la gateway injectée au démarrage
L'URL n'est pas figée au build : `index.html` charge `/config.js`, que nginx sert depuis un
fichier écrit au démarrage du conteneur par `/docker-entrypoint.d/40-runtime-config.sh` à partir
de `GATEWAY_PUBLIC_URL` (valeur validée et échappée). La même image fonctionne donc dans tout
environnement. Le navigateur appelle directement la gateway (CORS configuré pour l'origine du
frontend) : aucun autre service n'est contacté.

### C50. Jeton en mémoire uniquement
Le jeton vit dans l'état React de la session : ni `localStorage`, ni cookie. Il ne peut donc
pas être lu par un script injecté depuis le stockage du navigateur, au prix d'une reconnexion
après rechargement de la page (acceptable pour un outil métier). Un 401 de la gateway
déconnecte la session.

### C51. nginx non-root
Image `nginxinc/nginx-unprivileged` (uid 101, port 8080) plutôt que `nginx:alpine` (root, port
80). Le fichier de configuration d'exécution est écrit dans `/tmp`, seul emplacement
inscriptible par cet utilisateur ; Compose publie `3000:8080`.

### C52. QR codes
Fiche d'un lot : PNG généré par le passport-service (ZXing), récupéré avec le jeton. Page
publique (sans jeton) : QR de sa propre adresse généré dans le navigateur en SVG (pas de canvas
requis). Sur la fiche d'un lot, le QR n'est demandé qu'après la réponse du passeport (voir D35).

### C53. Formulaires d'écriture masqués pour l'auditeur
L'interface masque les formulaires d'écriture pour le rôle AUDITOR ; la sécurité réelle reste
sur la gateway (403), l'interface ne fait qu'éviter des actions vouées à l'échec.

### C54. Tests contre une gateway simulée et parcours réel
Tests Vitest + Testing Library contre une gateway simulée en mémoire, au plus près du contrat
(jeton, rôles, ProblemDetail, chaîne, falsification, repli du certificat). En complément, un
parcours réel a été joué dans Microsoft Edge (piloté par `playwright-core`, outil jetable hors
dépôt) sur le frontend construit, la vraie gateway et les vrais services.

## Phase 8 : Docker partie A, Postman, démo de panne (2026-12-01)

### C55. Assemblage Compose : `include:` confirmé
Le choix C3 est confirmé avec les deux parties complètes : `docker compose config` passe (8
services, réseau `tracechain-net`, 3 volumes nommés, 4 dépendances `service_healthy`,
`restart: unless-stopped` partout). `COMPLIANCE_LATENCY_MS` reste surchargeable depuis le shell
(`COMPLIANCE_LATENCY_MS=5000 docker compose up -d compliance-service`), ce qu'utilise la démo de
lenteur ; vérifié dans la configuration résolue. Les healthchecks Java testent `"status":"UP"`
exactement, et non un simple « UP ».

### C56. Collection Postman exécutable telle quelle et rejouable
41 requêtes en 9 dossiers ordonnés, 85 assertions (statut, format ProblemDetail, contenu
métier). Les jetons, identifiants de produit et de lot sont propagés par variables de
collection ; le code de lot et la référence produit sont générés à chaque exécution, ce qui
permet de rejouer la collection sur la même base. L'environnement ne contient aucun mot de
passe (valeurs fournies à l'exécution, `--env-var` avec newman). La collection est générée par un
script (hors dépôt) pour éviter les erreurs d'échappement JSON.

### C57. Identifiants de certificats de démonstration (contrat pour la phase 2)
Collection, scripts et tests utilisent `GOTS-2026-0001` (valide), `OEKO-2023-0007` (expiré) et
`FAKE-0000` (inconnu). Le jeu de données du compliance-service (phase 2) devra contenir les deux
premiers, et ne pas contenir le troisième.

### C58. Scripts shell portables
`scripts/lib-http.sh` (fonctions communes), `api-scenarios.sh` (équivalent curl/grpcurl de la
collection) et `demo-panne.sh` : bash 4, `set -euo pipefail`, aucune dépendance à `jq` (extraction
par `sed`), `LC_NUMERIC=C` pour les durées, code de sortie 0 si tout est conforme et 1 sinon,
`trap` qui remet toujours le compliance-service en marche sans latence. grpcurl tourne dans un
conteneur (`fullstorydev/grpcurl:v1.9.3`) relié au réseau Compose, car le port gRPC n'est pas
publié. Fins de ligne LF imposées par `scripts/.gitattributes`.

### C59. Vérification sans Docker par un stub SOAP
En l'absence du compliance-service (phase 2) et de Docker, la collection et le scénario de panne
ont été exécutés sur la pile réelle (gateway, passport, trace, deux PostgreSQL) avec un stub
SOAP jetable conforme au XSD, qui respecte `COMPLIANCE_LATENCY_MS`.

## Phase 9 : Compose B, traçage, Testcontainers, CI (2026-12-01)

### C60. OpenTelemetry vers Zipkin sans le starter Zipkin
Dans Boot 4.1, `spring-boot-starter-zipkin` s'appuie sur le pont Brave. Pour respecter « Micrometer
Tracing + OpenTelemetry », chaque service déclare directement `spring-boot-micrometer-tracing-opentelemetry`,
`micrometer-tracing-bridge-otel`, `opentelemetry-exporter-zipkin` et `spring-boot-zipkin` (émetteur HTTP),
ce qui active `ZipkinWithOpenTelemetryTracingAutoConfiguration`. `spring-boot-starter-opentelemetry` a
aussi été écarté : il ajoute des exportateurs OTLP (traces et métriques) sans destinataire ici.
Propriétés Boot 4 : `management.tracing.export.zipkin.endpoint` (et non `management.zipkin.tracing.*`
de Boot 3) et `management.tracing.sampling.probability`, alimentées par `ZIPKIN_ENDPOINT` et
`TRACING_SAMPLING_PROBABILITY` (1.0 : tout est échantillonné, adapté à la démo).

### C61. traceId dans chaque ligne de log
`logging.pattern.correlation: "[${spring.application.name:},%X{traceId:-},%X{spanId:-}] "` dans les
quatre services. Sur la gateway WebFlux, `spring.reactor.context-propagation: auto` est nécessaire
pour que le contexte de trace suive les opérateurs Reactor jusqu'aux logs.

### C62. Propagation jusqu'au SOAP
gRPC (client et serveur) et HTTP (gateway, Spring MVC) sont instrumentés automatiquement ; Spring
WS ne l'est pas. Le passport-service ajoute une observation Micrometer autour de chaque tentative
`VerifyCertificate` (span « soap VerifyCertificate », visible même en échec) et un `ClientInterceptor`
qui injecte le `traceparent` du span courant dans la requête HTTP SOAP.

### C63. Zipkin dans Compose
Image `openzipkin/zipkin:3` (stockage en mémoire, utilisateur non-root `zipkin`), healthcheck
`docker-healthcheck` fourni par l'image (vérifié dans sa configuration sur le registre Docker Hub).
Aucun service n'en dépend au démarrage : l'export des spans est asynchrone et une indisponibilité
de Zipkin ne doit pas bloquer l'application.

### C64. CI GitHub Actions
Quatre jobs : `java` (`mvn -B -ntp verify` sur le réacteur racine, cache Maven ; Testcontainers
s'exécute, Docker étant disponible sur les runners), `frontend` (`npm ci`, lint, tests, build ; cache
npm), `compose` (`docker compose config`), et `images` (matrice des cinq services, build
multi-stage avec cache GHA, affichage de la taille et échec si l'utilisateur effectif est root). Un
service sans Dockerfile est signalé et ignoré, ce qui laisse la CI verte avant la phase 2. Versions
majeures des actions lues sur l'API GitHub (checkout v7, setup-java v6, setup-node v7,
upload-artifact v7, setup-buildx v4, build-push v7). Badge du README par lien relatif
(`../../actions/workflows/ci.yml/badge.svg`), sans nom de dépôt écrit en dur.

### C65. Script de démonstration d'intégrité autonome
`scripts/demo-integrite.sh` (partie B) ne dépend pas de `scripts/lib-http.sh` (partie A) : chaque ZIP
reste utilisable seul.

## Phase 10 : intégration de bout en bout (2026-12-01)

### C66. Fichiers non attribués par le découpage : socle commun
`docs/rapport/notes-choix.md` et `notes-difficultes.md` (journaux alimentés par les deux parties),
`scripts/.gitattributes` (LF pour les scripts des deux parties) et `scripts/smoke-test.sh` (test
d'intégration A + B, utile seulement après fusion) rejoignent le socle commun, identique dans les
deux ZIP. `scripts/lib-http.sh` et `api-scenarios.sh` (phase 8) sont dans la partie A. Contrôle :
chaque fichier suivi appartient à exactement un ensemble (socle, A ou B).

### C67. Smoke-test autonome, trois lots
`smoke-test.sh` n'utilise pas `lib-http.sh` (partie A) et attend lui-même l'état healthy (durée
mesurée depuis `STACK_STARTED_AT`). Il utilise trois lots, car une chaîne falsifiée refuse tout
nouveau maillon, y compris le rappel (D34), et un lot rappelé refuse les opérations : un lot
principal (opérations, timeline, QR, rappel, page publique), un lot falsifié, un lot pour la panne.
La trace Zipkin vérifiée est celle de l'opération au certificat valide (traceId imposé par un
en-tête `traceparent`), qui doit traverser les 4 services.

### C68. Préchauffage gRPC plutôt qu'une deadline plus longue
Augmenter la deadline (2 s, imposée par l'énoncé) aurait masqué D39 sans le résoudre. Le canal est
ouvert au démarrage par un appel sans effet de bord (voir D47).

## compliance-service (phase 2, réalisée le 2026-12-01 pour terminer la phase 10)

### C69. Fautes métier : exceptions + SoapFaultMappingExceptionResolver avec détail
`CertificateExpiredFault`, `CertificateNotFoundFault` et `SupplierNotFoundFault` (exceptions) sont
traduites en faute SOAP « Client » par un `SoapFaultMappingExceptionResolver` qui ajoute dans
`<detail>` l'élément du contrat (`VerifyCertificateFault` / `GetSupplierDeclarationFault`, type
`ComplianceFaultDetail`) : c'est ce que le client du passport-service désérialise. Un certificat
connu, non expiré mais révoqué n'est pas une faute : réponse `valid=false` (voir le XSD).

### C70. XSD embarqué tel quel, validation des requêtes et des réponses
Le pom copie `contracts/soap/compliance.xsd` dans le jar (`xsd/`) : le même fichier sert au WSDL
(`DefaultWsdl11Definition`, bean « compliance ») et au `PayloadValidatingInterceptor`
(requêtes et réponses). Aucune copie divergente du contrat.

### C71. H2 fichier + Flyway, date figée dans les tests
Schéma et données de démonstration par Flyway (comme les deux autres services), H2 fichier sur le
volume `compliance-data` (dossier `/data` créé avec le bon propriétaire dans l'image non-root).
Expiration calculée avec un `Clock` : les tests figent la date au 2026-12-01 pour rester stables.

### C72. Latence simulée par intercepteur d'endpoint
`COMPLIANCE_LATENCY_MS` est appliquée par un `EndpointInterceptor` (attente avant traitement) :
démontre les timeouts de lecture et le repli du passport-service sans toucher au code métier.

## Audit final (phase 15, 2026-12-01)

### C73. Timeout du frontend supérieur à celui de la gateway
20 s côté navigateur contre 15 s de `response-timeout` à la gateway : la gateway répond la
première (erreur propre), le navigateur ne coupe qu'en dernier recours.

### C75. Rapport : sommaire sur la page de garde, figures non flottantes
Titre et sommaire partagent la page 1 (budget de 10 pages, page de garde et sommaire compris) ;
figures placées à l'endroit du texte (`float`, `[H]`) et blocs titre + tableau gardés ensemble
(`needspace`). Paragraphe de contribution (partie A) dans `sections/09-contribution.md`, en
sous-section du chapitre 8 ; schémas : `architecture` et `circuit-breaker` (A), `hash-chain` (B) ;
`Dockerfile.report`, `preamble.tex` et `00-entete.md` avec `build-report.sh` (B).

### C76. Swagger UI publiée par la gateway
Le README doit donner l'URL de Swagger UI, or le passport-service n'est pas publié sur l'hôte. La
gateway route `/swagger-ui.html`, `/swagger-ui/**` et `/v3/api-docs/**` (GET) vers lui, sans
jeton : la documentation ne contient aucun secret et l'architecture garde un seul point d'entrée.
Le WSDL reste interne (lecture par `docker compose exec`) : le router aurait créé une dépendance
de la gateway vers le compliance-service.

### C74. Rapport d'audit dans le socle commun
`docs/AUDIT_FINAL.md` (notes par critère, risques de démonstration, checklist de répétition) concerne
les deux membres : socle commun, comme les notes du rapport.
