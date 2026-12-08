# Tests, difficultés, limites et pistes

## Tests

| Module | Tests | Intégration (style du service) |
|-------------------|---------|----------------------------------------------------------------------------------|
| passport-service | 74 | REST par MockMvc sur PostgreSQL 17 réel ; client gRPC sur serveur in-process ; client SOAP sur `MockWebServiceServer` (requêtes validées contre le XSD) ; Testcontainers |
| compliance-service | 17 | SOAP par `MockWebServiceClient` (réponses validées contre le XSD) ; WSDL et aller-retour SOAP en HTTP |
| trace-service | 32 | gRPC sur serveur in-process ; concurrence (24 appels simultanés) ; Testcontainers |
| api-gateway | 59 | gateway complète devant un amont simulé : 401, 403, CORS, documentation publique, propagation de la trace |
| frontend | 26 | client API, routeur, parcours complet sur gateway simulée (Vitest) |

`mvn test` à la racine : 5 modules, 182 tests, 0 échec, 0 test ignoré, Docker présent (les deux
tests Testcontainers démarrent un PostgreSQL éphémère). Les tests unitaires couvrent la logique
métier (calcul et vérification de la chaîne, règles des certificats, rappel, repli du
disjoncteur). Au-dessus, sur la pile Docker : `scripts/smoke-test.sh` (41 vérifications, 0 échec),
la collection Postman par newman (41 requêtes, 85 assertions, 0 échec) et les trois scripts de
démonstration, tous conformes. Aucun secret n'est écrit dans les tests.

## Difficultés

La migration vers **Spring Boot 4** a été la principale source d'écarts avec la documentation
disponible : starters devenus modulaires, propriété de l'adresse Zipkin renommée (désormais sous
`management.tracing.export`), starter Zipkin qui tire le pont Brave alors que
nous voulions OpenTelemetry, BOM Spring Cloud qui imposait une version plus ancienne de
Resilience4j (corrigé en important d'abord le BOM Resilience4j), nouveau paquet de la classe
PostgreSQL de Testcontainers 2, `@EnableWs` qui désactive le servlet SOAP. Chaque cas a été
diagnostiqué sur une sortie réelle et consigné. L'environnement Windows a ajouté ses pièges :
chemins de plus de 260 caractères qui font échouer `protoc`, `localhost` résolu en IPv6 dans
une image Alpine (healthcheck du frontend en échec), corps JSON accentués corrompus par Git Bash.
Enfin, l'intégration a révélé deux défauts invisibles en tests unitaires : la création
concurrente d'un même passeport (corrigée par une insertion idempotente) et le 504 du premier
appel gRPC (corrigé par l'ouverture anticipée du canal).

## Limites

- Une chaîne falsifiée refuse tout nouveau maillon, y compris le rappel : un lot frauduleux ne
  peut donc pas être rappelé dans la chaîne. La règle protège l'intégrité mais gêne ce cas.
- `RecordEvent` n'est pas idempotent : si la réponse se perd, rejouer l'appel créerait un
  doublon ; c'est pourquoi l'appel gRPC n'est pas rejoué automatiquement.
- Le compliance-service est simulé et sa base H2 n'accepte qu'une instance ; les utilisateurs
  de démonstration sont définis par variables d'environnement, sans gestion de comptes.
- Le pipeline CI n'a pas encore été exécuté ; les images Java (environ 305 Mo) pourraient être
  allégées.

## Pistes d'amélioration

Rendre `RecordEvent` idempotent par un champ `optional string request_id` (évolution compatible
de v1), ce qui autoriserait un retry sûr ; autoriser un événement `RECALL` marqué sur une chaîne
corrompue ; signer les maillons (champ `signature` déjà réservé pour v2) ; remplacer les
utilisateurs de démonstration par un fournisseur d'identité OAuth2 ; réduire les images par un
runtime Java construit avec `jlink` ; publier un événement asynchrone (Kafka ou RabbitMQ) à chaque
rappel pour notifier la marque.
