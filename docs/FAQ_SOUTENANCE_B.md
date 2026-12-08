# FAQ de soutenance : Arij Nasr (partie B)

Questions probables de l'enseignante, avec des réponses propres à TraceChain Textile. Chiffres
mesurés le 2026-12-01 (sorties dans `docs/rapport/notes-difficultes.md`).

## 1. Sur ma partie (trace-service, api-gateway, frontend, Docker B, traçage, CI)

**1. Pourquoi le trace-service est-il en gRPC ?**
Il n'est appelé que par le passport-service : pas de contrainte de navigateur. Le `.proto`
génère des stubs typés des deux côtés (une erreur de champ est une erreur de compilation), le
message Protobuf est binaire et compact sur HTTP/2, `GetHistory` utilise le streaming serveur, et
la deadline fait partie du protocole.

**2. Comment le hachage est-il calculé ?**
`HashCalculator` : `hex(SHA-256(previousHash + lotId + type + payload + timestamp))`, horodatage
ISO-8601 UTC à la milliseconde, `previousHash = "GENESIS"` pour le premier maillon.
`PayloadNormalizer` réécrit d'abord le payload JSON sous forme compacte : deux payloads
équivalents mais formatés différemment donnent le même hachage.

**3. Que se passe-t-il si deux opérations arrivent en même temps sur un lot ?**
`TraceEventService.record` crée la tête de chaîne (`lot_chain`) par `INSERT ... ON CONFLICT DO
NOTHING`, puis la verrouille (`SELECT ... FOR UPDATE`) dans la transaction : les ajouts du même
lot sont sérialisés, ceux de lots différents restent parallèles. Le test de concurrence lance 24
`RecordEvent` simultanés : chaîne continue et valide.

**4. Comment `VerifyChain` détecte-t-il la fraude ?**
`ChainVerifier` recalcule chaque maillon et signale le premier incohérent : séquence discontinue,
`previousHash` qui ne pointe pas sur le précédent, ou hachage recalculé différent du stocké. Avec
`scripts/tamper.sql` (site du maillon 1 changé en « Usine non declaree ») : `valid=false`,
`firstCorruptedIndex=1`. Une chaîne corrompue refuse tout nouveau maillon : `FAILED_PRECONDITION`,
409 côté REST.

**5. Quels statuts gRPC renvoyez-vous ?**
Traduits par `GrpcExceptionAdvice` (`@GrpcAdvice`) : `INVALID_ARGUMENT` (identifiant, type ou
payload invalide), `NOT_FOUND` (lot sans événement), `FAILED_PRECONDITION` (chaîne corrompue),
`INTERNAL`. Côté passport : 400, 404, 409, et `DEADLINE_EXCEEDED` 504, `UNAVAILABLE` 503.
`LoggingServerInterceptor` journalise chaque appel avec statut et durée.

**6. Comment fonctionne la sécurité de la gateway ?**
`AuthController` (`POST /auth/token`) vérifie le mot de passe bcrypt (`CredentialsService`), puis
`JwtService` émet un jeton HS256 (sujet, rôles, émetteur `tracechain-gateway`, 60 min).
`AccessPolicy` classe la requête (public, lecture, écriture, refus) et `RoleAuthorizationManager`
vérifie le rôle. 401 et 403 sont des ProblemDetail JSON. La gateway est sans état : aucune session.

**7. Pourquoi les mots de passe ne sont-ils pas dans le dépôt ?**
`.env.example` ne contient que des hachages bcrypt et une clé JWT de démonstration ; `.env` est
ignoré par Git. Les tests génèrent leurs mots de passe et leurs clés à l'exécution
(`TestSecrets`, `crypto.randomUUID()` dans le frontend). Un `grep` du dépôt l'a vérifié.

**8. Pourquoi des Dockerfiles multi-stage, et pourquoi non-root ?**
L'étape `maven:3-eclipse-temurin-21` compile ; l'image finale `eclipse-temurin:21-jre-alpine`
ne garde que le JRE et le jar : environ 305 Mo décompressés au lieu d'embarquer JDK et Maven.
Utilisateur `tracechain` (uid 100) : une faille applicative ne donne pas root dans le conteneur.
Le frontend : `node:24-alpine` puis `nginx-unprivileged` (uid 101), 82 Mo.

**9. Comment fonctionne le traçage distribué ?**
Micrometer Tracing avec le pont OpenTelemetry dans les 4 services Java, export vers Zipkin ; le
contexte W3C `traceparent` traverse HTTP et gRPC automatiquement. Spring WS n'étant pas
instrumenté, le passport-service crée le span « soap VerifyCertificate » et injecte l'en-tête.
Chaque log porte `[service,traceId,spanId]`. Mesure : 1 trace, 4 services, 11 spans.

**10. Que fait la CI, et a-t-elle tourné ?**
`.github/workflows/ci.yml`, à chaque push et pull request : `mvn verify` (Testcontainers inclus,
Docker étant présent sur les runners), lint, tests et build du frontend, `docker compose config`,
puis build des 5 images en matrice (taille affichée, échec si l'utilisateur est root). Elle n'a
pas encore tourné : le dépôt GitHub n'existe pas encore.

## 2. Sur la partie de Fedi

**11. Pourquoi le compliance-service est-il en SOAP ?**
Il représente un partenaire externe hérité (organisme de certification, ERP de marque) qui impose
son contrat. En contract-first, le XSD est la source de vérité : classes JAXB générées, WSDL
dérivé par `DefaultWsdl11Definition`, validation de chaque message contre le schéma.

**12. Comment une faute SOAP devient-elle un 422 ?**
`ComplianceFaultResolver` produit une faute `Client` avec, dans `<detail>`, un
`VerifyCertificateFault` (code `CERTIFICATE_EXPIRED` ou `CERTIFICATE_NOT_FOUND`). Le
`ComplianceSoapClient` du passport le désérialise en `CertificateRejectedException`, et
`ApiExceptionHandler` répond 422 en ProblemDetail avec `reason`.

**13. Pourquoi le circuit breaker n'est-il pas ouvert par un certificat expiré ?**
Un refus métier n'est pas une panne : `CertificateRejectedException` est dans les
`ignore-exceptions` du retry et du disjoncteur. Seules les erreurs techniques
(`WebServiceIOException`, `ComplianceTechnicalException`...) comptent.

**14. Que se passe-t-il si le passport-service démarre avant le trace-service ?**
Il démarre quand même : il ne dépend que de sa base. `TraceChannelWarmup` tente d'ouvrir le
canal gRPC ; en cas d'échec, il journalise un avertissement et le canal se reconnecte seul.
Pendant l'indisponibilité, les appels gRPC répondent 503.

**15. Le passeport public expose-t-il des données internes ?**
Non : `PublicPassportResponse` ne contient que le produit, le pays, le statut, le rappel et les
étapes (type, site, statut du certificat, date), sans identifiant interne ni hachage. La route
`/public/passport/{lotCode}` est la seule de l'API ouverte sans jeton.

## 3. Sur les slides de Fedi (1 à 7)

**16. Slide 1 : le QR code est-il réel ?**
Oui : produit par `GET /api/v1/lots/1/passport/qr` (PNG, ZXing) pour le lot `LOT-2026-001`. Il
encode `PUBLIC_PASSPORT_BASE_URL/LOT-2026-001`, soit `http://localhost:3000/p/LOT-2026-001` en
démonstration.

**17. Slide 4 : pourquoi une base par service ?**
Chaque service est seul propriétaire de ses données : le journal n'est modifiable que par le
trace-service, ce qui rend la détection de fraude crédible, et les services évoluent et
démarrent indépendamment. Contrepartie : pas de jointure entre services, d'où l'orchestration
par le passport-service.

**18. Slide 5 : pourquoi Java 21 et Spring Boot 4.1.2 alors que l'énoncé dit Java 17 et Boot 3.3 ?**
L'énoncé fixe un minimum. Java 21 est la LTS courante et Boot 4 apporte le support officiel de
Spring gRPC (la bibliothèque communautaire n'est pas compatible avec Boot 4). Coût : noms
d'artefacts et de propriétés changés, vérifiés un par un par des builds réels.

**19. Slide 6 : que signifie « OpenAPI = code, 0 écart » ?**
La spécification générée par springdoc depuis le code est comparée au contrat écrit à la main :
mêmes 15 opérations, paramètres, codes et schémas. Le contrôle a déjà détecté un écart réel
(longueur minimale de `certificateId`), corrigé.

**20. Slide 7 : pourquoi ne pas augmenter la deadline gRPC pour éviter le 504 du premier appel ?**
Cela aurait masqué le problème sans le résoudre, et notre spécification fixe la deadline à 2 s. La
connexion est ouverte au démarrage (`TraceChannelWarmup`), si bien que la deadline de 2 s ne
couvre plus que l'appel lui-même.
