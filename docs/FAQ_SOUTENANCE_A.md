# FAQ de soutenance : Fedi Sayadi (partie A)

Questions probables de l'enseignante, avec des réponses propres à TraceChain Textile. Chiffres
mesurés le 2026-12-01 (sorties dans `docs/rapport/notes-difficultes.md`).

## 1. Sur ma partie (passport-service, compliance-service, résilience)

**1. Pourquoi le passport-service est-il en REST ?**
Il est appelé par un navigateur (le frontend) et par le public (page du QR code). REST s'appuie
sur ce que tout client HTTP comprend : ressources (`/api/v1/lots/{id}`), verbes, codes de statut,
JSON lisible. Le contrat `contracts/openapi/passport-v1.yaml` est servi par Swagger UI
(http://localhost:8080/swagger-ui.html via la gateway).

**2. Comment garantissez-vous que l'OpenAPI correspond au code ?**
Le contrat a été écrit d'abord. springdoc produit la spécification depuis le code
(`/v3/api-docs`) ; `OpenApiDocumentationTest` vérifie les `operationId` et l'exporte, puis un
comparateur compare chemins, paramètres, codes et schémas : 15 opérations, 0 écart. Ce contrôle a
trouvé un vrai défaut : `certificateId` n'avait pas la longueur minimale de 3 du XSD.

**3. Comment les erreurs REST sont-elles gérées ?**
Un seul `@RestControllerAdvice`, `ApiExceptionHandler`, convertit chaque exception en
`ProblemDetail` (`application/problem+json`) : 400 validation (avec la liste `errors`), 404, 409
(lot rappelé, chaîne corrompue, doublon), 422 (règle métier, certificat refusé), 503 (trace
indisponible), 504 (deadline gRPC). Aucune entité JPA n'est exposée : DTO et MapStruct.

**4. Que veut dire contract-first pour le compliance-service ?**
L'ordre a été : `compliance.xsd` écrit dès le socle commun ; classes JAXB générées par
`jaxb-maven-plugin` (jamais écrites ni commitées) ; WSDL dérivé par `DefaultWsdl11Definition`
(bean `compliance`, servi sur `/ws/compliance.wsdl`) ; enfin `ComplianceEndpoint` avec deux
`@PayloadRoot`. Le même XSD valide chaque requête et réponse (`PayloadValidatingInterceptor`).

**5. Comment le SOAP Fault est-il produit et consommé ?**
Les services lèvent `CertificateExpiredFault`, `CertificateNotFoundFault` ou
`SupplierNotFoundFault`. `ComplianceFaultResolver` (un `SoapFaultMappingExceptionResolver`) en
fait une faute `Client` et ajoute dans `<detail>` l'élément `VerifyCertificateFault` du contrat.
Côté passport, `ComplianceSoapClient` désérialise ce détail : `CertificateRejectedException`,
puis 422 `CERTIFICATE_EXPIRED`. Un certificat révoqué n'est pas une faute : `valid=false`, 422
`CERTIFICATE_REVOKED`.

**6. Quelle différence entre retry et circuit breaker, et dans quel ordre ?**
Le retry rejoue un échec ponctuel (3 tentatives, 200 ms puis 400 ms). Le circuit breaker protège
d'une panne durable : après 50 % d'échecs sur 10 appels (minimum 5), il s'ouvre 30 s et
n'appelle plus du tout le service. Dans `CertificateVerifier`, le retry entoure le disjoncteur :
chaque tentative est comptée. Les refus métier sont ignorés par les deux.

**7. Quel est le repli, et pourquoi pas une erreur ?**
Si l'organisme est injoignable ou le disjoncteur ouvert, l'opération est quand même enregistrée
dans la chaîne avec `CERTIFICATE_UNVERIFIED` (réponse 201). La production n'est pas bloquée par
un tiers, et l'absence de vérification reste visible dans le passeport : jamais de 500.

**8. Quels timeouts avez-vous, et comment les avez-vous vérifiés ?**
SOAP : connexion 2 s, lecture 3 s (`JdkHttpClientMessageSender`, déclaré comme bean pour être
initialisé). gRPC : deadline 2 s par appel (`withDeadlineAfter` dans `TraceClient`). Base : 5 s.
Zipkin : 1 s / 10 s. `demo-panne.sh` avec `COMPLIANCE_LATENCY_MS=5000` : repli en 9,66 s,
borné par 3 × 3 s plus le backoff, au lieu de 3 × 5 s.

**9. Pourquoi la première opération pendant la panne prend-elle 9,67 s ?**
Le conteneur arrêté n'est plus résolu par le DNS de Compose : chaque tentative attend le timeout
de connexion de 2 s, trois fois avec le backoff. Dès que le disjoncteur s'ouvre, le repli prend
0,04 s sans appel SOAP. Sans Docker, la connexion était refusée tout de suite (0,76 s).

**10. Quels défauts avez-vous trouvés en intégration ?**
Deux. La création concurrente du passeport (`/passport` et `/passport/qr` en parallèle) violait
`uk_passport_lot` : corrigée par `PassportRepository.insertIfAbsent` (`INSERT ... ON CONFLICT
DO NOTHING`) et un test à 8 appels simultanés. Le premier appel gRPC donnait 504 alors que le
maillon était écrit : `TraceChannelWarmup` ouvre le canal au démarrage (507 ms mesurées).

## 2. Sur la partie d'Arij

**11. Comment le trace-service empêche-t-il deux maillons de bifurquer ?**
`TraceEventService.record` s'exécute dans une transaction qui crée la tête de chaîne du lot
(`lot_chain`, `INSERT ... ON CONFLICT DO NOTHING`) puis la verrouille (`SELECT ... FOR UPDATE`,
`LotChainRepository`) : les ajouts sur un même lot sont sérialisés, les lots différents restent
parallèles. Test : 24 `RecordEvent` simultanés, chaîne valide.

**12. Que détecte exactement `VerifyChain` ?**
`ChainVerifier` recalcule toute la chaîne : séquence discontinue (maillon supprimé ou inséré),
`previousHash` qui ne pointe pas sur le précédent, hachage recalculé différent du stocké. Il
renvoie `valid` et l'indice du premier maillon corrompu (1 après `tamper.sql`).

**13. Comment la gateway sécurise-t-elle l'API ?**
`POST /auth/token` vérifie le mot de passe bcrypt (`CredentialsService`) et `JwtService` émet un
jeton HS256 de 60 minutes signé par `JWT_SECRET`. `AccessPolicy` classe chaque requête (public,
lecture, écriture) et `RoleAuthorizationManager` vérifie le rôle : 401 sans jeton, 403 pour un
auditeur qui écrit, toujours en ProblemDetail.

**14. Où est stocké le jeton dans le frontend ?**
Uniquement en mémoire (`session.tsx`) : perdu au rechargement, jamais dans `localStorage`, donc
non lisible par un script injecté qui fouillerait le stockage. Un 401 sur un jeton présent
ramène à l'écran de connexion.

**15. À quoi servent Testcontainers dans le projet ?**
`PassportTestcontainersTest` et `TraceTestcontainersTest` démarrent un vrai PostgreSQL
`postgres:17-alpine` (`@ServiceConnection`) : même moteur qu'en production, migrations Flyway
comprises. Ils sont ignorés sans Docker (`disabledWithoutDocker`) et ont tourné le 2026-12-01.

## 3. Sur les slides d'Arij (8 à 13)

**16. Slide 8 : pourquoi `GetHistory` en streaming plutôt qu'une liste ?**
L'historique d'un lot n'a pas de taille bornée : le serveur envoie les maillons un par un, sans
construire une réponse unique en mémoire. Le passport-service consomme le flux et l'agrège en
timeline JSON pour le navigateur.

**17. Slide 8 : à quoi servent `reserved` et `optional` dans le `.proto` ?**
`reserved 15; reserved "signature";` interdit de réutiliser un numéro et un nom prévus pour une
version 2. `optional` (`first_corrupted_index`, `from_sequence`) distingue « absent » de « 0 ».
Un changement incompatible passera par un paquet `tracechain.trace.v2` servi en parallèle.

**18. Slide 10 : pourquoi HS256 et pas RS256 ?**
Une seule application signe et vérifie (la gateway) : une clé symétrique suffit. Avec plusieurs
émetteurs ou vérificateurs indépendants, RS256 éviterait de partager le secret ; c'est la piste
OAuth2 du bilan.

**19. Slide 11 : comment l'ordre de démarrage est-il garanti ?**
`depends_on: condition: service_healthy` : chaque service attend que sa base réponde à
`pg_isready`, et la gateway attend le passport-service. Les healthchecks des services Java
interrogent `/actuator/health`. Mesure : 8/8 healthy en 70 s, images construites.

**20. Slide 12 : que prouve la trace Zipkin ?**
Un seul `traceId` relie la gateway, le passport-service, l'appel SOAP, le compliance-service,
l'appel gRPC et le trace-service : 11 spans, 4 services. Spring WS n'étant pas instrumenté,
le passport-service crée le span SOAP et injecte `traceparent` par `TracePropagationInterceptor`.
