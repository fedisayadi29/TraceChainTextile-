# Collection Postman : scénarios API de TraceChain Textile (partie A, Fedi Sayadi)

Tous les appels passent par l'api-gateway (`baseUrl`, défaut `http://localhost:8080`), comme
le ferait le frontend. 41 requêtes réparties en 9 dossiers à exécuter dans l'ordre ; chaque
requête porte des tests (statut HTTP, format ProblemDetail des erreurs, contenu métier).

| Dossier | Scénarios |
|---------|-----------|
| 00 Santé | gateway UP |
| 01 Authentification | jeton MANUFACTURER, jeton AUDITOR, mauvais mot de passe (401) |
| 02 Contrôle d'accès | sans jeton (401 + `WWW-Authenticate`), jeton invalide (401), auditeur en écriture (403) |
| 03 Produits | création 201 + Location, liste paginée, lecture, PUT, doublon 409, corps invalide 400 (détail par champ), tri interdit 400, inexistant 404, suppression bloquée 409, suppression 204 |
| 04 Lots | création 201, lecture, filtre par statut, doublon 409, produit inexistant 422, invalide 400, inexistant 404 |
| 05 Opérations | sans certificat 201, certificat valide 201 `VERIFIED`, expiré 422 `CERTIFICATE_EXPIRED`, inconnu 422 `CERTIFICATE_NOT_FOUND`, type invalide 400, auditeur 403 |
| 06 Traçabilité | timeline (2 maillons chaînés depuis `GENESIS`), intégrité valide (auditeur), passeport, QR `image/png` |
| 07 Rappel | rappel 201, lot `RECALLED`, second rappel 409, opération sur lot rappelé 409 |
| 08 Route publique | passeport public sans jeton (rappel visible, étapes sans hachage), lot inconnu 404 |

## Variables

`tracechain.postman_environment.json` ne contient **aucun mot de passe** : `manufacturerPassword`
et `auditorPassword` sont vides et doivent être fournis à l'exécution (comptes de démonstration
décrits dans `contracts/README.md`). Les identifiants de certificats (`certValid`, `certExpired`,
`certUnknown`) doivent exister dans le jeu de données du compliance-service.

Le code de lot et la référence produit sont générés à chaque exécution : la collection peut
être rejouée sur la même base.

## Exécution

Interface Postman : importer la collection et l'environnement, renseigner les deux mots de
passe (valeur courante), puis « Run collection ».

Ligne de commande (newman), pile démarrée par `docker compose up --build` :

```bash
npx newman@6.2.3 run postman/tracechain.postman_collection.json \
  -e postman/tracechain.postman_environment.json \
  --env-var "manufacturerPassword=$DEMO_MANUFACTURER_PASSWORD" \
  --env-var "auditorPassword=$DEMO_AUDITOR_PASSWORD"
```

Équivalent sans Postman : `scripts/api-scenarios.sh` (curl et grpcurl).
