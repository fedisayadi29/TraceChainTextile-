# Notes de difficultés (alimentent le chapitre 8 du rapport)

Chaque entrée : symptôme observé (sortie réelle), cause, correction.

## Phase 1 : socle commun (2026-12-01)

### D1. Poste de développement sans Java, Maven, Docker ni Git
- Symptôme : `java`, `mvn`, `docker`, `git` absents du PATH et des dossiers d'installation.
- Correction : outillage portable téléchargé dans un dossier temporaire, avec vérification des
  sommes publiées : JDK Temurin 21.0.13.1+2 (SHA-256 de l'API Adoptium), Maven 3.9.16
  (SHA-512 de Maven Central), docker-compose v5.8.1 autonome (SHA-256 de la release GitHub).
  Le binaire Compose seul suffit pour `docker compose config` (pas de moteur Docker requis).
- Reste à vérifier sur un poste avec Docker : `docker compose up --build`.

### D2. Spring Cloud ne cible pas exactement Boot 4.1
- Constat : `spring-cloud-build` 5.0.5 (train 2025.1.5) est construit sur Boot 4.0.10, la
  5.1.0 (train 2026.0.0) sur Boot 4.2.0.
- Vérification : la classe `CompatibilityVerifierProperties` de `spring-cloud-commons` 5.0.5
  déclare `4.0.x` et `4.1.x` comme compatibles (et le vérificateur est désactivé par défaut).
- Choix : 2025.1.5 (voir notes-choix C1). Le démarrage réel de la gateway sera vérifié en phase 5.

### D3. `resilience4j-spring-boot4` absent du BOM Resilience4j
- Symptôme : `'dependencies.dependency.version' for io.github.resilience4j:resilience4j-spring-boot4:jar is missing.`
- Cause : `resilience4j-bom` 2.4.0 ne liste que `resilience4j-spring-boot3`, alors que
  l'artefact `resilience4j-spring-boot4:2.4.0` existe sur Maven Central.
- Correction : entrée explicite dans le `dependencyManagement` du pom parent.

### D4. Conflit de BOM : Resilience4j rétrogradé en 2.3.0
- Symptôme : `resilience4j-circuitbreaker:jar:2.3.0` et `resilience4j-retry:jar:2.3.0` résolus
  alors que le BOM 2.4.0 était importé.
- Cause : `spring-cloud-dependencies` 2025.1.5 gère aussi Resilience4j (via
  spring-cloud-circuitbreaker) ; entre BOM importés, le premier déclaré l'emporte.
- Correction : `resilience4j-bom` importé avant `spring-cloud-dependencies`. Après correction :
  core, circuitbreaker, retry et spring-boot4 tous en 2.4.0.

### D5. Jackson 2 présent à côté de Jackson 3
- Constat : `com.fasterxml.jackson.core:jackson-databind:2.21.7` tiré par
  springdoc 3.1.1 → swagger-core-jakarta 2.2.55, alors que Boot 4 utilise Jackson 3
  (`tools.jackson.core:jackson-databind:3.1.7`).
- Impact : aucun conflit de classes (paquets différents) ; à garder en tête en phase 4 : les
  annotations et le mapper de l'application sont ceux de Jackson 3.

### D6. Licence OpenAPI 3.1
- Symptôme (swagger-parser 2.1.49) : `attribute info.license.identifier is missing`.
- Cause : en OpenAPI 3.1, `license` exige un identifiant SPDX ou une URL.
- Correction : champ `license` retiré (facultatif).

### D7. Validation OpenAPI : outil Node refusé
- `npx @redocly/cli@latest` a été refusé par la politique d'exécution de l'environnement.
  Remplacé par swagger-parser 2.1.49 (Java, résolu par Maven), complété par des contrôles des
  paramètres de chemin et de l'unicité des `operationId`.

### D8. Inclusion Compose et fichier `.env`
- Constat : avec `env_file: .env` dans `include:`, l'absence de `.env` donne une erreur
  système peu lisible (`GetFileAttributesEx ... .env: The system cannot find the file`).
- Correction : `env_file` retiré (le `.env` racine sert déjà à l'interpolation des fichiers
  inclus, vérifié) ; l'oubli du `.env` affiche désormais les messages `${VAR:?...}`
  (« PASSPORT_DB_NAME manquant (copier .env.example en .env) »).

### D9. gRPC : deux familles de starters
- Constat : les anciens starters `org.springframework.grpc:spring-grpc-*-spring-boot-starter`
  s'arrêtent en 1.0.3 ; avec Boot 4.1, les starters sont dans Boot
  (`org.springframework.boot:spring-boot-starter-grpc-server` / `-client` / `-test`, version 4.1.2)
  et le parent Boot préconfigure `protobuf-maven-plugin` 5.1.11 (protoc 4.36.2 +
  protoc-gen-grpc-java 1.84.1).

## Phase 3 : trace-service gRPC (2026-12-01)

### D10. `@GrpcAdvice` : vérification avant usage
- Le cadre citait `@GrpcAdvice`, une annotation historiquement propre à net.devh. Vérification
  dans le jar `spring-grpc-core` 1.1.2 : `org.springframework.grpc.server.advice.GrpcAdvice`
  (méta-annotée `@Component`) et `@GrpcExceptionHandler(Class[])` existent ; une méthode de
  traitement peut renvoyer un `io.grpc.Status`. `@GrpcService` est méta-annotée `@Service`,
  mais `@GlobalServerInterceptor` n'est pas un stéréotype : l'intercepteur porte en plus
  `@Component`.

### D11. Dépendance de test qui active Liquibase
- `io.zonky.test:embedded-postgres` 2.2.3 déclare `liquibase-core` et `flyway-core` en
  dépendances de compilation. Spring Boot aurait auto-configuré Liquibase sans fichier de
  changements. Correction : exclusion des deux artefacts (Flyway vient déjà du starter Boot).

### D12. Les statuts d'erreur échappaient à l'intercepteur de logs
- Symptôme : 42 lignes de log de l'intercepteur pendant les tests, toutes « -> OK », alors
  que des appels se terminaient en NOT_FOUND, INVALID_ARGUMENT, etc.
- Cause : l'intercepteur de gestion des exceptions de Spring gRPC
  (`GrpcExceptionHandlerInterceptor`, `getOrder() = 1`, lu par `javap`) entourait notre
  intercepteur, qui n'avait pas d'ordre (`LOWEST_PRECEDENCE`) : il fermait l'appel d'origine
  avec le statut d'erreur sans repasser par nous.
- Correction : `@Order(0)` sur `LoggingServerInterceptor`, et un test dédié
  (`LoggingServerInterceptorTest`) qui vérifie la ligne `VerifyChain -> NOT_FOUND`.

### D13. Stub Mockito strict inutilisé
- Symptôme : `UnnecessaryStubbing` dans `refusesToAppendToCorruptedChain`.
- Cause : la chaîne altérée est rejetée avant la comparaison du dernier hachage de la tête,
  donc le stub `getLastHash()` n'est pas appelé dans ce scénario.
- Correction : stubs de la tête déclarés `lenient()` dans l'utilitaire de test.

### D14. Avertissement « Mockito is currently self-attaching »
- Cause : sur JDK 21, Mockito s'attache dynamiquement comme agent, ce que les JDK futurs
  refuseront.
- Correction (méthode documentée par Mockito) : `maven-dependency-plugin:properties` puis
  `-javaagent:${org.mockito:mockito-core:jar}` dans l'`argLine` de Surefire. Avertissement disparu.

### D15. Démonstration sans Docker
- Pas de moteur Docker : la démonstration réelle a utilisé un serveur PostgreSQL 17.12 autonome
  (binaires zonky), le jar du service lancé uniquement avec les variables d'environnement de
  Compose, et grpcurl v1.9.4 (somme SHA-256 vérifiée). `tamper.sql` a été exécuté tel quel
  par JDBC.
- Sous PowerShell 5.1, le JSON envoyé à grpcurl par un pipe recevait un BOM UTF-8
  (`invalid character 'ï'`) : requêtes passées par fichiers sans BOM et redirection `cmd`.
- Le processus `postgres` lancé par le serveur de démonstration a survécu à l'arrêt de son
  lanceur ; il a été identifié (chemin et ligne de commande) puis arrêté.
- Reste à vérifier sur un poste avec Docker : build de l'image, taille, utilisateur non-root
  et healthcheck (commandes dans `trace-service/README.md`), et `TraceTestcontainersTest`.

### Extraits réels (démonstration du 2026-12-01, pour le rapport ch. 5)

Chaîne de 3 maillons (grpcurl `RecordEvent` × 3) :
```
sequence 0  previous_hash GENESIS                                   hash 28609fd56caf4a51ecbd0f90ba9f366d8210fdde389a7fc4df62042df4f73d29
sequence 1  previous_hash 28609fd5...4f73d29                        hash d9170f2ae60c67e6d797671d92accf866800f7267f947e11a08a2e4966eb8fb2
sequence 2  previous_hash d9170f2a...66eb8fb2                       hash e98e20683266787ae6f70a24da5d92bf2ec6ae38392052b272b80dea7bd8efda
```
Après `scripts/tamper.sql` (`lot_id=LOT-2026-005 sequence=1 event_type=DYEING payload={"site": "Usine non declaree"}`) :
```
VerifyChain -> { "checked_events": "2", "first_corrupted_index": "1",
                 "reason": "hachage recalculé différent du hachage stocké : contenu du maillon altéré" }
WARN  TraceEventService       : Chaîne corrompue : lot=LOT-2026-005 maillon=1 raison=hachage recalculé différent du hachage stocké : contenu du maillon altéré
WARN  LoggingServerInterceptor: gRPC tracechain.trace.v1.TraceService/RecordEvent -> FAILED_PRECONDITION en 6 ms : chaîne du lot LOT-2026-005 corrompue au maillon 1 : ...
```

## Phase 4 : passport-service, domaine REST (2026-12-01)

### D16. Noms de classes de test Boot 4 vérifiés avant usage
- `@AutoConfigureMockMvc` a changé de paquet dans Boot 4 : il se trouve dans
  `org.springframework.boot.webmvc.test.autoconfigure` (module `spring-boot-webmvc-test`, starter
  `spring-boot-starter-webmvc-test`), vérifié dans le jar avant d'écrire les tests. Les
  propriétés springdoc utilisées (`override-with-generic-response`,
  `default-produces-media-type`, `writer-with-order-by-keys`) ont été vérifiées dans les
  métadonnées de `springdoc-openapi-starter-common` 3.1.1.

### D17. 26 écarts entre la spécification générée et le contrat
- Premier passage du comparateur : 26 écarts sur 8 opérations, de quatre sortes :
  - type de contenu `*/*` dans le généré, au lieu d'`application/json` (réalité : JSON) →
    `springdoc.default-produces-media-type` ;
  - `format: int32` absent du contrat pour `page`, `size`, `quantity` et les métadonnées de page
    (réalité : `int` Java) → contrat complété ;
  - motif du `lotCode` absent des réponses générées → `@Schema(pattern)` sur `LotResponse` ;
  - `minLength: 1` sur `reference` (venant de `@NotBlank`, redondant avec le motif `{3,30}`) →
    `@NotNull`.
- Second passage : 8 opérations comparées, 0 écart ; contrat toujours valide (OpenAPI 3.1,
  swagger-parser).

### D18. Démonstration sans Docker
- Même méthode qu'en phase 3 : PostgreSQL 17.12 autonome (zonky) avec une base `passport`, jar
  lancé uniquement avec les variables d'environnement de Compose, appels `curl`. Le processus
  `postgres` orphelin a été cette fois recherché par sa ligne de commande (dossier de données et
  port) puis arrêté ; ports 55433 et 8081 libérés.
- Reste à vérifier sur un poste avec Docker : build de l'image, utilisateur non-root et
  healthcheck (commandes dans `passport-service/README.md`), et `PassportTestcontainersTest`.

## Phase 5 : api-gateway (2026-12-01)

### D19. Noms vérifiés avant usage (Spring Cloud 2025.1 / Spring Security 7 / Boot 4)
- Starter : `org.springframework.cloud:spring-cloud-starter-gateway-server-webflux` (5.0.5 via
  le BOM 2025.1.5). Les propriétés du Gateway 5 sont désormais sous
  `spring.cloud.gateway.server.webflux.*` (et non `spring.cloud.gateway.*`), notamment
  `httpclient.connect-timeout` / `response-timeout`, vérifiées dans les métadonnées du jar.
- Spring Security 7 : `ReactiveAuthorizationManager` expose `authorize(...)`, qui renvoie un
  `AuthorizationResult` (vérifié par `javap`) ; c'est cette méthode qui est implémentée.
- Boot 4 : `LocalServerPort` dans `org.springframework.boot.test.web.server`,
  `AutoConfigureWebTestClient` dans `org.springframework.boot.webtestclient.autoconfigure`
  (starter `spring-boot-starter-webflux-test`).

### D20. Assertion sur le rejet d'un jeton forgé
- Symptôme : `tokenSignedWithAnotherKeyIsRejected` en échec alors que le jeton était bien
  rejeté.
- Cause : le message de `BadJwtException` est « Failed to validate the token » ; « Invalid
  signature » figure dans la cause Nimbus (`BadJWSException`).
- Correction : assertion sur le type `BadJwtException` et sur la cause racine.

### D21. Avertissement Hibernate Validator HV000271
- Symptôme : « Using `@Valid` on a container (java.util.List) is deprecated » pour `users` (notre
  classe) et pour `routes`.
- Correction pour notre code : `List<@Valid DemoUser>`. L'avertissement sur `routes` subsiste :
  il provient de la classe `GatewayProperties` de Spring Cloud Gateway 5.0.5, hors de notre
  périmètre.

### D22. Démonstration sans Docker
- Gateway lancée avec les variables lues dans `.env.example` (seule `PASSPORT_SERVICE_URI`
  remplacée), ce qui valide aussi les hachages bcrypt et le secret de démonstration du dépôt.
  Amont simulé par un petit serveur HTTP du JDK qui renvoie ce qu'il reçoit. Corps JSON passés
  par fichiers pour éviter les problèmes de guillemets et de BOM de PowerShell 5.1.
- Reste à vérifier sur un poste avec Docker : build de l'image, utilisateur non-root et
  healthcheck (commandes dans `api-gateway/README.md`).

### Extraits réels (démonstration du 2026-12-01, pour le rapport ch. 7)
```
POST /auth/token -> 200 OK en 56 ms
POST /auth/token -> 401 UNAUTHORIZED en 65 ms          (mauvais mot de passe)
GET /api/v1/products -> 401 UNAUTHORIZED en 5 ms       (sans jeton)
GET /api/v1/lots/4/integrity -> 200 OK en 142 ms       (AUDITOR)
POST /api/v1/products -> 403 FORBIDDEN en 3 ms         (AUDITOR)
POST /api/v1/products -> 201 CREATED en 7 ms           (MANUFACTURER, traceparent transmis)
GET /public/passport/LOT-2026-001 -> 200 OK en 11 ms   (sans jeton, réécrit en /api/v1/public/passport/LOT-2026-001)
GET /api/v1/products -> 401 UNAUTHORIZED en 5 ms       (jeton auditeur dont la charge a été remplacée par celle du fabricant)
```

## Phase 6 : passport-service, appels inter-services (2026-12-01)

### D23. API vérifiées avant usage
- Client gRPC Boot 4.1 : les canaux se déclarent sous `spring.grpc.client.channel.<nom>`
  (`target`, `ssl.enabled`, `default.deadline`), lu dans `GrpcClientProperties$Channel` par `javap`.
- Spring WS 5.0.3 : `JdkHttpClientMessageSender` (`setConnectionTimeout`, `setRequestTimeout`).
- Resilience4j 2.4.0 pour Boot 4 : propriétés d'instance (`sliding-window-size`,
  `enable-exponential-backoff`, `record-exceptions`...) et identifiants Actuator `circuitbreakers`
  / `retries`, lus dans le jar.
- Boot 4 : `spring-boot-starter-aop` s'arrête à 4.0.0-M2, remplacé par `spring-boot-starter-aspectj`
  (raison supplémentaire de C39).

### D24. Transport SOAP jamais initialisé (défaut qui aurait cassé la production)
- Symptôme : `IllegalStateException: HttpClient is not available` dans le seul test utilisant un
  vrai serveur HTTP ; les autres tests passaient, car `MockWebServiceServer` remplace le transport.
- Cause : `JdkHttpClientMessageSender` créé par `new` dans une méthode de configuration ;
  Spring n'appelait donc pas son `afterPropertiesSet()`, qui construit le client HTTP.
- Correction : l'émetteur est déclaré comme `@Bean`. Leçon : un test au moins doit passer par le
  vrai transport.

### D25. Propriété dynamique de test non remplacée
- Symptôme : 0 requête reçue par le serveur SOAP lent, repli immédiat (« I/O error: null »).
- Cause : `COMPLIANCE_SOAP_URI` était déjà enregistrée par la classe de base des tests ; la
  déclaration de la sous-classe ne l'a pas remplacée, et l'appel partait vers le port par défaut.
- Diagnostic : appel reproduit isolément (même transport, serveur lent) : il expire bien
  (`HttpTimeoutException: request timed out`).
- Correction : la sous-classe surcharge directement `tracechain.compliance.uri` et
  `tracechain.compliance.read-timeout`.

### D26. Serveur de test mono-thread
- Symptôme : 2 requêtes comptées au lieu de 3.
- Cause : le `HttpServer` du JDK traite une requête à la fois par défaut ; la 3e tentative
  attendait derrière la 2e, encore en sommeil.
- Correction : `setExecutor(Executors.newCachedThreadPool())`.

### D27. Variables manquantes pour le test Testcontainers
- `PassportTestcontainersTest` (ignoré sans Docker) n'hérite pas de la classe de base : en CI, il
  aurait échoué faute des nouvelles variables obligatoires. Correction : utilitaire commun
  `TestEnvironment` utilisé par les deux.

### D28. Contrat OpenAPI : 8 écarts sur 15 opérations
- 502 manquant (cinq opérations qui appellent le trace-service), 502/503/504 manquants sur le
  passeport public, `minLength: 0` produit par `@Size(max)`, `format: binary` du PNG : contrat
  complété. Après correction : 15/15 opérations conformes, 0 écart, contrat valide.

### D29. Démonstration sans Docker ni compliance-service
- Bout en bout partiel réel : vrai passport-service + vrai trace-service + deux PostgreSQL 17.12
  (zonky), compliance-service absent (rien n'écoute sur 8083). Le premier démarrage simultané des
  deux PostgreSQL a échoué (`initdb` en concurrence sur l'extraction des binaires partagés) ; un
  démarrage décalé a réglé le problème. Sous Windows, une connexion refusée remonte du client HTTP
  du JDK avec un message vide (« I/O error: null »).
- Non démontrables sans le compliance-service : certificats valide, expiré et inconnu
  (couverts par les tests d'intégration avec MockWebServiceServer). Commandes Docker dans
  `passport-service/README.md`.

### Extraits réels (démonstration du 2026-12-01, pour le rapport ch. 6)
```
POST /lots/4/operations (sans certificat)          -> 201 NOT_PROVIDED          0,85 s
GET /actuator/circuitbreakers                       -> state=CLOSED bufferedCalls=0
POST /lots/4/operations (GOTS-2026-0001)            -> 201 CERTIFICATE_UNVERIFIED 0,83 s (3 tentatives)
GET /actuator/circuitbreakers                       -> state=CLOSED failedCalls=3
POST /lots/4/operations (OEKO-2026-0012)            -> 201 CERTIFICATE_UNVERIFIED 0,67 s
GET /actuator/circuitbreakers                       -> state=OPEN failureRate=100.0% failedCalls=5 notPermittedCalls=1
POST /lots/4/operations (GOTS-2026-0001)            -> 201 CERTIFICATE_UNVERIFIED 0,058 s (aucun appel SOAP)
WARN CertificateVerifier : Repli CERTIFICATE_UNVERIFIED pour GOTS-2026-0001 après 3 tentative(s) : I/O error: null
WARN CertificateVerifier : Repli CERTIFICATE_UNVERIFIED pour OEKO-2026-0012 : circuit breaker compliance ouvert
GET /lots/4/integrity (VerifyChain réel)            -> valid=true checkedEvents=4
GET /lots/3/timeline, trace-service arrêté         -> 503 grpcStatus=UNAVAILABLE 0,027 s
```

## Phase 7 : frontend React (2026-12-01)

### D30. Versions npm choisies selon les dépendances de pairs
- Versions et dépendances de pairs lues sur le registre (`npm view`) avant d'écrire le
  `package.json` (versions épinglées). TypeScript 7.0.2 est publié, mais `typescript-eslint`
  8.74 exige `typescript >=4.8.4 <6.1.0` : TypeScript **6.0.3** retenu. Vite 8.4 + plugin React
  6.3 + Vitest 5.1 compatibles entre eux.
- Projet écrit à la main plutôt que par `npm create vite` : l'exécution d'un générateur distant
  (comme `npx @redocly/cli@latest` en phase 1) aurait pu être refusée.

### D31. Règles React Compiler du plugin hooks 7
- Symptômes : `react-hooks/immutability` (mutation d'une valeur issue de `useState` pour garder
  le jeton), puis `react-hooks/refs` (ref passée à une fonction pendant le rendu).
- Correction de conception plutôt que contournement : le client HTTP lit le jeton de la session
  et est recréé à chaque connexion ou déconnexion ; plus de ref ni d'état mutable.
- `@typescript-eslint/require-await` sur une fonction `async` sans `await` de la gateway simulée :
  rendue synchrone. Résultat : `eslint . --max-warnings 0` sans aucun message.

### D32. Défaut d'interface : formulaire démonté après une opération
- Symptôme (test de parcours) : le message de résultat de l'opération (dont l'avertissement
  `CERTIFICATE_UNVERIFIED`) disparaissait aussitôt.
- Cause : le rechargement de la fiche du lot repassait par l'état « chargement », ce qui
  démontait tout l'écran, formulaire et message compris.
- Correction : `useResource.reload` conserve les données affichées jusqu'à l'arrivée des
  nouvelles.

### D33. Pas de navigateur intégré ni de Docker : parcours réel avec Edge
- Les outils de navigateur intégré ne sont pas disponibles dans cette session, et ne peuvent de
  toute façon pas ouvrir un `localhost` démarré par l'agent. Solution : Microsoft Edge 158 (fourni
  avec Windows 11) piloté en mode headless par `playwright-core` 1.65.1, installé dans un dossier
  jetable (aucun navigateur téléchargé).
- Pile réelle : deux PostgreSQL 17.12, trace-service, passport-service, api-gateway (variables
  de `.env.example`), frontend construit servi par `vite preview` sur le port 3000.
- Sous PowerShell 5.1, les guillemets d'un argument JSON passé à `node` étaient retirés : commande
  passée par fichier.

### D34. Rappel refusé sur une chaîne falsifiée (comportement à documenter)
- Après `scripts/tamper.sql`, le rappel du lot est refusé : le trace-service n'ajoute aucun
  maillon à une chaîne corrompue (`FAILED_PRECONDITION`, choix C14), et la gateway répond 409,
  affiché par l'interface. C'est cohérent avec la règle « on ne chaîne jamais sur un maillon
  falsifié », mais cela empêche de rappeler un lot dont la chaîne a été falsifiée, alors que c'est
  précisément un cas où un rappel peut être souhaité. Limite à discuter au rapport (piste :
  autoriser l'événement RECALL sur une chaîne corrompue, en le marquant comme tel).

### D35. Défaut côté passport-service : création concurrente du passeport (corrigé en phase 10, voir D46)
- Symptôme (parcours réel) : 409 « la requête viole une contrainte d'unicité » à la première
  ouverture d'une fiche de lot. Journal du passport-service : `la valeur d'une clé dupliquée
  rompt la contrainte unique « uk_passport_lot »` sur `/passport/qr`.
- Cause : `/passport` et `/passport/qr` appelés en parallèle ; chacun fait « lire, sinon créer »
  sans protection contre la concurrence. Le filet de l'advice a fonctionné (409 et non 500).
- Contournement côté frontend (phase 7) : le QR n'est demandé qu'après la réponse du passeport.
  Le parcours réel ne produit plus d'erreur.
- **Correctif à faire dans le passport-service (partie A)**, hors du périmètre de la phase 7 :
  création idempotente (`INSERT ... ON CONFLICT (lot_id) DO NOTHING` puis relecture, comme pour la
  tête de chaîne du trace-service), avec un test de concurrence.

### D36. Points non vérifiables sans Docker
- `nginx -t`, build de l'image, utilisateur non-root, healthcheck, redirection des routes SPA par
  nginx et génération de `/config.js` au démarrage : commandes dans `frontend/README.md`. Les
  fichiers exécutés dans le conteneur ont été contrôlés (LF, sans BOM) et `.gitattributes` force LF.

### Extraits réels (parcours Edge du 2026-12-01, pour le rapport ch. 7)
```
URL après accès direct à /lots/4 sans session : /login
Message d'erreur : Non authentifié (401) identifiant ou mot de passe incorrect
Résultat : Opération n°1 enregistrée dans la chaîne. Certificat non vérifié L'organisme de certification était injoignable ...
Intégrité : Chaîne intègre · 2 maillon(s) vérifié(s)
tamper.sql : lot_id=10 sequence=1 event_type=DYEING payload={"site": "Usine non declaree", ...} (1 ligne(s))
Intégrité : Chaîne corrompue · maillon 1 (hachage recalculé différent du hachage stocké : contenu du maillon altéré)
Rappel sur chaîne falsifiée : Service de traçabilité : FAILED_PRECONDITION (409) ...
Page publique : Ce lot a fait l'objet d'un rappel. ... | Lot LOT-2026-003 Rappelé | ...
Auditeur : formulaires d'écriture visibles : 0, bouton d'intégrité : 1
Réponses HTTP en erreur observées : 401 POST /auth/token ; 409 POST /api/v1/lots/10/recall
```

## Phase 8 : Docker partie A, Postman, démo de panne (2026-12-01)

### D37. Ni bash, ni WSL, ni Docker : scripts shell non exécutés
- `bash`, `sh` et Docker sont absents, WSL n'est pas installé, et le téléchargement d'un shell
  POSIX portable (busybox-w32, somme SHA-256 publiée) a été refusé par la politique d'exécution
  de l'environnement : ni exécution ni contrôle syntaxique réels de `api-scenarios.sh` et
  `demo-panne.sh`.
- Compensation : relecture ligne à ligne (correction de l'extraction JSON pour la sortie
  indentée de grpcurl, `LC_NUMERIC=C` pour `printf %.2f` sous une locale française), fichiers
  contrôlés en LF sans BOM, et scénario de `demo-panne.sh` rejoué pas à pas sur la pile réelle
  par un équivalent PowerShell (voir les extraits ci-dessous).

### D38. Image grpcurl
- Le tag `fullstorydev/grpcurl:v1.9.4` n'existe pas sur Docker Hub (HTTP 404), alors que le
  binaire 1.9.4 existe. Tag publié le plus récent : `v1.9.3`, retenu.

### D39. Premier appel gRPC à froid : 504 alors que l'événement est enregistré (corrigé en phase 10, voir D47)
- Symptôme : au premier passage de newman, juste après le démarrage, la première opération
  répond 504. Journal du passport-service : `DEADLINE_EXCEEDED ... connecting_and_lb_delay=1311300600ns`.
  Journal du trace-service : `Maillon ajouté : lot=5 sequence=0` puis `RecordEvent -> OK en 821 ms`.
- Cause : le canal gRPC se connecte au premier usage (1,3 s), puis le serveur, encore froid,
  traite l'appel en 821 ms ; la deadline de 2 s expire côté client alors que le serveur a
  réussi. Résultat ambigu : le client voit une erreur, l'événement est pourtant dans la chaîne.
  Rejouer l'appel créerait un doublon.
- À chaud, la même collection passe entièrement (85/85).
- Pistes de correctif (passport-service et contrat, à arbitrer) : préchauffer le canal au
  démarrage (connexion anticipée ou appel de santé gRPC) ; rendre `RecordEvent` idempotent par un
  champ `optional string request_id` (évolution compatible de v1) que le trace-service
  dédoublonne, ce qui autoriserait ensuite un retry sûr.

### D40. Le disjoncteur dépend de l'historique récent
- Dans la démonstration, le disjoncteur s'est ouvert dès le premier appel en panne (3 échecs sur
  6 appels = 50 %), car sa fenêtre contenait déjà 3 succès. Sur une fenêtre vierge, il s'ouvre au
  cours du deuxième appel. Le script vérifie donc l'état OPEN après la série d'appels, et non
  après un nombre fixe d'appels.

### D41. `docker compose up --build` complet impossible avant la phase 2
- `compose.part-a.yml` référence `compliance-service/Dockerfile`, qui n'existe pas encore
  (phase 2 non faite). Démarrage partiel possible en nommant les services :
  `docker compose up -d --build passport-db trace-db trace-service passport-service api-gateway frontend zipkin`.

### Extraits réels (pile locale sans Docker, compliance simulé, 2026-12-01)
```
newman (à froid) : requests 41/0 échec, assertions 85/3 échecs (premier appel gRPC : 504, D39)
newman (à chaud) : requests 41/0 échec, assertions 85/0 échec, durée 2,4 s
1. nominal                    -> 201 VERIFIED 0,11 s ; disjoncteur CLOSED
2. arrêt du compliance-service
3. DYEING                     -> 201 CERTIFICATE_UNVERIFIED 0,76 s ; OPEN failureRate=50.0%
   SEWING                     -> 201 CERTIFICATE_UNVERIFIED 0,05 s ; OPEN notPermittedCalls=1
   QUALITY_CHECK              -> 201 CERTIFICATE_UNVERIFIED 0,05 s ; OPEN notPermittedCalls=2
4. redémarrage, attente 30 s  -> HALF_OPEN ; 2 appels VERIFIED ; CLOSED
5. latence 5000 ms            -> 201 CERTIFICATE_UNVERIFIED 9,71 s (3 timeouts de 3 s + backoff)
```

## Phase 9 : Compose B, traçage, Testcontainers, CI (2026-12-01)

### D42. Traçage Boot 4 : starter Zipkin = Brave, propriétés renommées
- Lecture des POM et des métadonnées des jars : `spring-boot-starter-zipkin` 4.1.2 dépend de
  `micrometer-tracing-bridge-brave` ; l'export OpenTelemetry vers Zipkin passe par
  `ZipkinWithOpenTelemetryTracingAutoConfiguration` (conditionnée par `ZipkinSpanExporter`) ;
  l'endpoint se configure par `management.tracing.export.zipkin.endpoint`. Voir C60.

### D43. Spring WS non instrumenté
- `spring-ws-core` 5.0.3 ne contient aucune classe d'observation : sans action, la trace se serait
  arrêtée au passport-service pour l'appel SOAP. Correction : observation Micrometer +
  `ClientInterceptor` de propagation (C62). Vérifié : l'en-tête reçu par le serveur SOAP porte le
  traceId et, comme span parent, l'identifiant exact du span « soap verifycertificate ».

### D44. Test de propagation à adapter
- Symptôme : `traceHeadersArePropagatedToUpstream...` échoue une fois le traçage actif : attendu
  `00-4bf92f…-00f067aa0ba902b7-01`, reçu `00-4bf92f…-f5785dda08d83a4a-01`.
- Analyse : comportement correct, la gateway est devenue un maillon de la trace (même traceId,
  span parent remplacé par le sien). Test renommé et réécrit pour vérifier exactement cela.

### D45. Outils de vérification refusés
- Téléchargement d'actionlint (release GitHub, somme publiée) refusé par la politique d'exécution,
  comme busybox en phase 8 : syntaxe du workflow non vérifiée par actionlint. Contrôle de
  remplacement : analyse YAML (js-yaml) de la structure (déclencheurs, jobs, dépendances,
  actions). Commande à exécuter : `docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:latest -color`.
- Ni Docker ni bash : `docker compose up` de la partie B, healthchecks, images, tests
  Testcontainers (ignorés localement) et `demo-integrite.sh` non exécutés ; le scénario du script
  a été rejoué pas à pas sur la pile réelle.

### Extraits réels (pile locale, Zipkin 3.6.1 réel, compliance simulé, 2026-12-01)
```
GET /api/v2/trace/882bc1282f4e3fd992080df472873716 : 10 spans, 3 services : api-gateway, passport-service, trace-service
  api-gateway       SERVER http post                                      parent=0000000000000001 (traceparent client)
  api-gateway       CLIENT http post
  passport-service  SERVER http post /api/v1/lots/{lotid}/operations
  passport-service         soap verifycertificate                          522,6 ms
  passport-service  CLIENT tracechain.trace.v1.traceservice/recordevent     97,7 ms
  trace-service     SERVER tracechain.trace.v1.traceservice/recordevent     48,4 ms
Serveur SOAP : VerifyCertificate GOTS-2026-0001 traceparent=00-06ee21e2…6506-d0c3df8e26b35199-01
               (d0c3df8e26b35199 = id du span « soap verifycertificate » dans Zipkin)
Logs, traceId 3ffabb5a7f8c7cd567244df80b2c8849 :
  INFO [api-gateway,3ffabb5a…8849,f3c5d305233e4001] RequestIdWebFilter : POST /api/v1/lots/5/operations -> 201 CREATED en 782 ms
  WARN [passport-service,3ffabb5a…8849,d50d81140c48da1c] CertificateVerifier : Repli CERTIFICATE_UNVERIFIED ... après 3 tentative(s)
  INFO [trace-service,3ffabb5a…8849,6d8cb981dc1f1f4e] TraceEventService : Maillon ajouté : lot=5 sequence=3
  Zipkin : 3 spans « soap verifycertificate » en erreur (les 3 tentatives du retry), puis recordevent OK
demo-integrite (équivalent) : valid=true (3 maillons) -> tamper.sql -> valid=false, firstCorruptedIndex=1 -> nouvelle opération 409
```

## Phase 10 : intégration de bout en bout (2026-12-01)

### D46. Correction de D35 (passport-service, partie A)
- `PassportRepository.insertIfAbsent` : `INSERT ... ON CONFLICT (lot_id) DO NOTHING` puis relecture.
  Sous PostgreSQL (READ COMMITTED), l'appel concurrent attend la validation de l'autre insertion,
  n'insère rien, et sa relecture voit le passeport validé. Le constructeur public de `Passport`,
  devenu inutile, est retiré.
- Test ajouté : `TraceabilityIntegrationTest.concurrentFirstPassportRequestsAllSucceedWithTheSamePassport`
  (8 appels simultanés sur un lot neuf, PostgreSQL 17 réel) : vert. Le test n'a pas été exécuté
  contre l'ancien code (pas de Git pour revenir en arrière) : il démontre que le correctif tient,
  pas qu'il aurait reproduit l'erreur à coup sûr.
- Le séquencement côté frontend (phase 7) est conservé : il reste correct et n'a plus de rôle
  de contournement.

### D47. Correction de D39 (passport-service, partie A)
- `TraceChannelWarmup` : à `ApplicationReadyEvent`, un `VerifyChain` sur le lot "0" (inexistant,
  réponse NOT_FOUND, aucun effet de bord) ouvre la connexion gRPC et réveille le serveur avant que
  le passport-service n'accepte du trafic. Échec toléré (trace-service absent) : simple
  avertissement, le canal se reconnectera seul.
- Mesures réelles : « Canal gRPC trace-service prêt en 507 ms » puis 442 ms au démarrage (coût
  qui tombait auparavant sur la première requête) ; trace-service : `VerifyChain -> NOT_FOUND en
  91 ms`. Premier appel métier après démarrage : 201 en 250 ms, puis 201 en 1346 ms (pile
  fraîchement construite), contre 504 avant correctif.
- L'idempotence de `RecordEvent` (champ `request_id`) reste une piste d'évolution du contrat v1,
  non nécessaire pour la démonstration.

### D48. Chemins Windows de plus de 260 caractères (protoc)
- Symptôme : `mvn test` de la copie « ZIP A » dans le scratchpad échoue : `protoc-gen-…: The system
  cannot find the path specified`.
- Cause : le plugin gRPC Java est copié dans `target/protobuf-maven-plugin/.../artifacts/`, soit
  261 caractères depuis ce dossier temporaire profond (184 depuis le dépôt) : au-delà de MAX_PATH.
- Contournement de vérification : `subst T: <dossier de fusion>` (lecteur retiré ensuite). Sans
  effet dans Docker et la CI (Linux). Conseil pour le README : extraire les ZIP dans un chemin
  court sous Windows.

### D49. Compose d'un ZIP seul
- `docker compose config` échoue dans chaque ZIP seul : le `docker-compose.yml` du socle inclut
  les deux parties, et `api-gateway` (B) dépend de `passport-service` (A). `compose.part-a.yml` est
  valide seul ; `compose.part-b.yml` seul ne l'est pas. Conforme à la consigne (chaque ZIP compile
  et teste seul ; la pile complète démarre après fusion) : aucun changement.

### D50. Docker toujours absent : `docker compose up --build -d` non exécuté
- Ni moteur Docker, ni bash, ni Git sur la machine : la consigne principale (une commande sur
  machine neuve) n'est pas vérifiée ici. De plus, le build échouera tant que le compliance-service
  (phase 2) n'a ni code ni Dockerfile (D41) : `smoke-test.sh` est écrit pour le dépôt complet.
- Compensation : parcours de `smoke-test.sh` (étapes 2 à 12) rejoué à l'identique par un
  équivalent PowerShell sur la pile réelle (jars de la copie fusionnée, 2 PostgreSQL 17, Zipkin
  3.6.1, compliance simulé). Deux erreurs de ce script de rejeu (identifiant de lot pollué par la
  sortie d'une fonction ; journal du simulateur écrasé à son redémarrage) ont été corrigées dans
  le rejeu lui-même : aucune ne concernait le code du projet.

### Extraits réels (copie fusionnée, pile locale sans Docker, 2026-12-01)
```
Découpage : 235 fichiers suivis = socle 17 + A 99 + B 119 ; non attribués 0 ; attribués deux fois 0
Fusion (A puis B, sans écrasement) : 235 copiés, 17 identiques (socle), 0 conflit ; 0 écart avec le dépôt
mvn test ZIP A : passport-service 74 tests (1 ignoré) BUILD SUCCESS
mvn test ZIP B : trace-service 32 (1 ignoré), api-gateway 52 BUILD SUCCESS ; frontend : npm ci, 25/25 tests, lint, build OK
mvn package copie fusionnée : 4 modules SUCCESS, 3 jars ; docker compose config : 8 services
Pile démarrée depuis la copie fusionnée en 45,3 s ; rejeu du smoke-test : 38 OK, 1 ÉCHEC
  OK   certificat valide 201 VERIFIED ; expiré 422 CERTIFICATE_EXPIRED ; inconnu 422 CERTIFICATE_NOT_FOUND
  OK   tamper.sql : lot_id=6 sequence=1 -> intégrité False, premier maillon corrompu 1
  OK   panne : 3 x 201 CERTIFICATE_UNVERIFIED (851, 369, 291 ms), disjoncteur OPEN (failureRate 80 %)
  OK   traceId 15e026625d619d7ea2f952d300d413a8 : 10 spans, api-gateway -> passport-service -> soap -> trace-service
  ÉCHEC « une seule trace traverse les 4 services » : compliance-service absent de Zipkin (simulateur
       sans traçage ; vrai service en phase 2) ; le simulateur a bien reçu traceparent=00-15e02662…
```

## Phase 10 avec Docker, compliance-service et audit final (2026-12-01, après installation de Docker)

### D51. Installation de l'outillage
- Docker Desktop 4.101.0 (client 29.10.1, Compose v5.8.1), WSL 2 et Git 2.56.1 (avec bash 5.3)
  installés par winget (empreintes vérifiées, élévation acceptée par l'utilisateur). WSL 2 a exigé
  un redémarrage (« virtualization is not enabled » avant). actionlint en conteneur refusé par la
  politique d'autorisation : non exécuté.

### D52. Premier `docker compose up --build -d` : compliance-service sans Dockerfile
- Sortie réelle : `target compliance-service: failed to solve: failed to read dockerfile: open
  Dockerfile: no such file or directory` (79 s). Correction : réalisation du compliance-service
  (phase 2, demandée par l'utilisateur pour terminer la phase 10).

### D53. Spring WS : `@EnableWs` désactive l'auto-configuration de Boot
- Symptôme : WSDL en 404 ; journal `Mapping servlets: dispatcherServlet urls=[/]` (aucun
  MessageDispatcherServlet). Les tests MockWebServiceClient passaient : ils contournent le servlet.
- Cause : `WebServicesAutoConfiguration` se retire dès qu'un `WsConfigurationSupport` existe, ce que
  crée `@EnableWs`. Correction : retrait de l'annotation (Boot applique `@EnableWs` et reprend le
  `WsConfigurer`) ; ajout d'un test du WSDL et d'un aller-retour SOAP réel en HTTP.
- Piège de test : `xpath(...).evaluatesTo(false)` convertit le nœud en booléen XPath (toujours vrai
  s'il existe) ; comparaison faite sur le texte ("false").

### D54. Écart de contrat REST / SOAP sur `certificateId`
- Le XSD impose 3 caractères minimum, le passport-service aucun : « AB » aurait passé la validation
  REST puis provoqué une faute de validation SOAP illisible pour le client. Correction : `@Size(min = 3)`
  et `minLength: 3` dans le contrat OpenAPI (resynchronisé : 15/15 opérations, 0 écart).

### D55. Frontend « unhealthy » dans Docker
- Healthcheck `wget http://localhost:8080/` : `Connection refused` dans le conteneur alors que le
  site répond depuis l'hôte. Cause : sur Alpine, `localhost` se résout d'abord en `::1` et nginx
  n'écoute qu'en IPv4 (`listen 8080`). Vérifié (`localhost` ECHEC, `127.0.0.1` OK). Correction :
  `127.0.0.1` dans `frontend/Dockerfile` et `compose.part-b.yml`.

### D56. Corps JSON accentués sous Git Bash (Windows)
- `smoke-test.sh` : rappel en 400 « Failed to read request ». Cause : un argument non ASCII
  (« Défaut ») passé à curl.exe est converti dans la page de code Windows (UTF-8 invalide). Le rejeu
  PowerShell passait (corps écrit dans un fichier UTF-8). Correction dans `smoke-test.sh`,
  `lib-http.sh` et `demo-integrite.sh` : corps écrit dans un fichier temporaire, `--data-binary @`.

### D57. Timeouts implicites relevés par l'audit
- `fetch` du frontend (aucun délai), pool JDBC Hikari (30 s implicites), export Zipkin (délais
  par défaut). Corrections : `AbortSignal.timeout` 20 s (+ test), `connection-timeout: 5000`,
  `management.tracing.export.zipkin.connect-timeout: 1s` et `read-timeout: 10s`.

### D58. Repli SOAP plus lent dans Docker que sans Docker
- Premier appel pendant la panne : 9,67 s dans Docker (0,76 s sans Docker) : le conteneur arrêté
  n'est plus résolvable, chaque tentative attend le timeout de connexion (2 s) ; 3 tentatives +
  backoff. Les appels suivants sont repliés en 0,04 s (disjoncteur OPEN). À annoncer en démonstration.

### D59. Taille des images
- `docker images` (magasin containerd de Docker Desktop) affiche 419 à 461 Mo par service Java ;
  `docker history` : Alpine 9 Mo + paquets 44 Mo + JRE 165 Mo + application 65 à 87 Mo, soit environ
  305 Mo décompressés. Piste : runtime `jlink` (environ -100 Mo).

### Extraits réels (pile Docker, copie propre fusionnée, 2026-12-01)
```
docker compose up --build -d : exit=0 en 278 s (machine sans aucune image) ; 7/8 healthy (frontend : D55)
Après correctifs : exit=0 en 56 s, 8/8 healthy en 70 s (caches de build)
mvn test (racine, Docker présent) : 5 modules SUCCESS, 175 tests, 0 échec, 0 ignoré (Testcontainers exécutés)
scripts/smoke-test.sh : 41 OK, 0 ÉCHEC (code 0) ; trace 090e14939e2825d81332715e61804519 : 11 spans,
  api-gateway compliance-service passport-service trace-service
scripts/demo-integrite.sh : code 0 (valid=true 3 maillons -> tamper -> valid=false, index 1 -> 409)
scripts/api-scenarios.sh : code 0 (dont grpcurl list / GetHistory / VerifyChain)
scripts/demo-panne.sh : code 0 (CLOSED -> 3 replis -> OPEN -> HALF_OPEN -> CLOSED ; lenteur 5 s -> repli en 9,66 s)
newman : 41 requêtes, 85 assertions, 0 échec
Utilisateurs : uid=100(tracechain) pour les 4 services Java, uid=101(nginx) pour le frontend
```

## Phase 11 : rapport PDF (2026-12-01)

### D60. Chaîne d'outils du rapport en conteneurs
- pandoc, LaTeX, mermaid-cli et poppler absents de la machine : images Docker `pandoc/latex:3.14.0`
  (pandoc 3.14, XeTeX TeX Live 2026) et `minlag/mermaid-cli:12.0.1` (tags relevés sur Docker Hub ;
  l'outil s'annonce en 12.0.0). Il manquait `babel-french` (fichier `french.ldf`), `titlesec`,
  `enumitem`, `fvextra`, `needspace` et poppler : image dérivée `docs/rapport/Dockerfile.report`.

### D61. Mise en page corrigée après inspection des pages
- Premier rendu (10 pages) inspecté page par page : schémas Mermaid horizontaux illisibles,
  colonnes de tableaux qui se chevauchent (statuts gRPC, timeouts), nom de propriété qui déborde
  dans la marge, extraits de logs repliés. Corrections : schémas verticaux ou compacts
  (`wrappingWidth`), largeurs de colonnes, extraits coupés à la main, identifiant raccourci.
- Deuxième rendu : 11 pages (le contrôle de `build-report.sh` a échoué comme prévu, code 1) ;
  schéma d'architecture compacté (bases dans les boîtes des services), chapitre 2 réordonné.
- Titres orphelins en bas de page et ligne de tableau isolée : `\needspace`.
- Faute SOAP réelle capturée pour le rapport : `xml:lang="en"` sur un message français ; corrigé
  (`CLIENT,,fr`), test HTTP étendu, conteneur reconstruit, extrait recapturé.

## Phase 12 : présentation (2026-12-01)

### D62. Outils et inspection des slides
- python-pptx et LibreOffice absents : image `docs/presentation/Dockerfile.slides`
  (`python:3.12-slim-trixie`, python-pptx 1.0.2, LibreOffice 26.8.3.1, polices Carlito et Caladea,
  clones métriques de Calibri et Cambria : même mise en page que PowerPoint).
- Capture Zipkin par Edge sans fenêtre : code 13 tant que le chemin de sortie (avec espaces)
  n'était pas entre guillemets.
- Inspection des 13 slides : intitulés de tuiles non gras, encadré trop haut, colonne trop étroite,
  capture Zipkin illisible en demi-slide (recadrée sur la cascade des spans et agrandie, vérifiée
  en rendu 1920 px), puces repliées au-delà de 6 lignes (raccourcies). Le comptage par
  `pdftotext` mélange les colonnes : le nombre de lignes de corps a été contrôlé sur les images.

## Phases 13 et 14 : README, FAQ, ZIP (2026-12-01)

### D63. Commandes du README qui échouaient
- Swagger UI : le passport-service n'étant pas publié, aucune URL ne fonctionnait depuis l'hôte ;
  route publique ajoutée à la gateway (C76), vérifiée : 200 et rendu complet dans un navigateur.
- Exemple grpcurl : `VerifyChain` sur le lot 1 répondait `NotFound` (un lot du jeu de
  démonstration n'a aucun maillon sur une base neuve) ; l'exemple utilise le lot créé par
  l'exemple REST, exécuté dans le même shell : `GetHistory` puis `valid: true`.
- Test d'un README sur une copie dont le nom de projet Compose (`tracechain`) est déjà utilisé :
  Compose réutilise les conteneurs existants. Test refait après `docker compose down -v`.

### D64. Tests du frontend en échec depuis un lecteur `subst`
- Depuis `T:` (lecteur virtuel utilisé contre la limite des 260 caractères), 11 tests échouent :
  `Invalid Chai property: toHaveTextContent`. Vitest résout le fichier de configuration et les
  tests sous deux chemins (lecteur virtuel et chemin réel) : deux instances d'`expect`. Depuis le
  chemin réel du même ZIP : 26/26. Artefact de la vérification, sans effet pour un utilisateur.

## Versions vérifiées par résolution Maven réelle (module de vérification, `mvn dependency:resolve compile` : BUILD SUCCESS)

| Artefact | Version résolue | Gérée par |
|----------|-----------------|-----------|
| spring-boot | 4.1.2 | parent |
| spring-grpc-core / grpc-api / protobuf-java | 1.1.2 / 1.84.1 / 4.36.2 | BOM Boot |
| protobuf-maven-plugin (io.github.ascopes) | 5.1.11 | parent Boot |
| spring-cloud-gateway-server-webflux (starter `spring-cloud-starter-gateway-server-webflux`) | 5.0.5 | Spring Cloud 2025.1.5 |
| spring-security-oauth2-jose | 7.1.2 | BOM Boot |
| resilience4j-spring-boot4 / -circuitbreaker / -retry / -core | 2.4.0 | pom parent |
| springdoc-openapi-starter-webmvc-ui | 3.1.1 | pom parent |
| testcontainers / testcontainers-postgresql | 2.0.5 | BOM Boot |
| mapstruct (+ mapstruct-processor) | 1.6.3 | pom parent |
| zxing core / javase | 3.5.4 | pom parent |
| jaxb-maven-plugin (org.jvnet.jaxb) / jaxb-runtime | 4.0.16 / 4.0.9 | pom parent / BOM Boot |
| spring-ws-core | 5.0.3 | BOM Boot |
| flyway-core | 12.4.0 | BOM Boot |
| postgresql / h2 | 42.7.14 / 2.4.240 | BOM Boot |
| micrometer-tracing-bridge-otel / opentelemetry-exporter-zipkin | 1.7.2 / 1.62.0 | BOM Boot |
| jackson-databind (Jackson 3, `tools.jackson`) | 3.1.7 | BOM Boot |
| junit-jupiter-api / mockito-core | 6.0.3 / 5.23.0 | BOM Boot |
| embedded-postgres (zonky, tests trace-service) / binaires PostgreSQL | 2.2.3 / 17.12.0 | pom trace-service |
| grpcurl (outil de démonstration, hors build) | 1.9.4 | release GitHub, SHA-256 vérifié |
| spring-boot-grpc-client / spring-ws-core / spring-ws-test (passport-service) | 4.1.2 / 5.0.3 / 5.0.3 | BOM Boot |
| resilience4j-spring-boot4 / -circuitbreaker (passport-service, résolu) | 2.4.0 / 2.4.0 | pom parent |
| zxing javase (passport-service, résolu) | 3.5.4 | pom parent |
| spring-boot-micrometer-tracing-opentelemetry / spring-boot-zipkin (trace, passport, gateway) | 4.1.2 / 4.1.2 | BOM Boot |
| zipkin-server (démonstration locale, hors build) / image openzipkin/zipkin | 3.6.1 (SHA-1 vérifié) / 3 | Maven Central / Docker Hub |
| spring-boot-starter-webservices / -webservices-test, spring-ws-core, wsdl4j, h2 (compliance-service) | 4.1.2 / 4.1.2, 5.0.3, 1.6.3, 2.4.240 | BOM Boot |
