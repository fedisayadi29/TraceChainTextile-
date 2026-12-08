# Service gRPC : journal chaîné par hachage

## Contrat et évolution

`contracts/grpc/trace/v1/trace.proto` (paquet `tracechain.trace.v1`) définit trois RPC :
`RecordEvent` (unaire, ajoute un maillon), `GetHistory` (**streaming serveur** de `TraceEvent`)
et `VerifyChain` (unaire, renvoie `valid`, le nombre de maillons vérifiés et l'indice du premier
maillon corrompu). Un événement porte `eventId`, `lotId`, `type`, `payload`, `timestamp`,
`previousHash` et `hash`. L'évolution est prévue : `reserved 15; reserved "signature";` interdit de
réutiliser un champ prévu pour une version 2, les champs dont la présence compte sont `optional`
(`first_corrupted_index`, `from_sequence`), et tout changement incompatible passera par un
paquet `tracechain.trace.v2` servi en parallèle de v1.

## Chaîne de hachage et écriture en série

Chaque maillon contient l'empreinte du précédent :
`hash = hex(SHA-256(previousHash + lotId + type + payload + timestamp))`, avec `previousHash =
"GENESIS"` pour le premier maillon (figure 2). Modifier un maillon change son empreinte
recalculée, qui ne correspond plus ni à l'empreinte stockée ni au `previousHash` du suivant.

![Chaîne de hachage d'un lot et détection d'une falsification](diagrams/hash-chain.png){width=100%}

Deux opérations simultanées sur un même lot ne doivent pas lire la même tête de chaîne : la
chaîne bifurquerait. Chaque lot a donc une ligne de tête (`lot_chain`), créée de façon
idempotente (`INSERT ... ON CONFLICT DO NOTHING`) puis verrouillée (`SELECT ... FOR UPDATE`) dans
la transaction qui ajoute le maillon. Un test d'intégration lance 24 appels `RecordEvent`
simultanés sur un vrai PostgreSQL : la chaîne obtenue est continue et valide. Une chaîne déjà
corrompue refuse tout nouveau maillon (`FAILED_PRECONDITION`).

## Statuts, deadline et client

Le serveur traduit les exceptions par un `@GrpcAdvice`, et un intercepteur journalise chaque
appel avec son statut et sa durée. Côté passport-service, chaque appel reçoit sa propre deadline
de 2 s, et le flux de `GetHistory` est consommé puis agrégé en une timeline JSON.

\needspace{9\baselineskip}

| Statut gRPC | Cas | Réponse REST |
|----------------------------------|-------------------------------------------|---------------------|
| INVALID_ARGUMENT | identifiant, type ou payload invalide | 400 |
| NOT_FOUND | lot sans événement | 404 (ou timeline vide) |
| FAILED_PRECONDITION | chaîne déjà corrompue | 409 |
| DEADLINE_EXCEEDED | réponse au-delà de 2 s | 504 |
| UNAVAILABLE | trace-service injoignable | 503 |

Une difficulté réelle : au premier appel après démarrage, l'ouverture de la connexion consommait
plus d'une seconde de la deadline, et l'appel échouait en 504 alors que le maillon était
enregistré. Le canal est désormais ouvert au démarrage par un `VerifyChain` sans effet de bord
(mesure réelle : « Canal gRPC trace-service prêt en 507 ms »).

## Détection de fraude (sortie réelle de `scripts/demo-integrite.sh`, pile Docker)

```
[OK] WEAVING -> maillon 0 ; DYEING -> maillon 1 ; SEWING -> maillon 2
{"lotId":11,"valid":true,"checkedEvents":3,"firstCorruptedIndex":null,...}
tamper.sql : 11 | 1 | DYEING | {"site": "Usine non declaree", ...}
{"lotId":11,"valid":false,"checkedEvents":2,"firstCorruptedIndex":1,
 "reason":"hachage recalculé différent du hachage stocké : contenu du maillon altéré",...}
[OK] nouvelle opération refusée (FAILED_PRECONDITION -> 409)
```
