# Plan de la démonstration en direct (environ 7 minutes)

Placée après la slide 12, avant le bilan (slide 13). Sous Windows : terminal **Git Bash** ouvert à
la racine du dépôt. Toutes les commandes et tous les résultats attendus ci-dessous ont été
exécutés sur la pile Docker le 2026-12-01 (sorties dans `assets/backup/`).

## Avant la soutenance (10 minutes avant, hors chronomètre)

```bash
docker compose up -d --wait                       # images construites la veille ; 8 × healthy
docker compose restart passport-service && docker compose up -d --wait passport-service
                                                  # disjoncteur remis à CLOSED (environ 16 s)
```
Ouvrir trois onglets : http://localhost:3000 (déconnecté), http://localhost:9411 (Zipkin),
et le terminal Git Bash. Comptes : `fabricant` / `Manufacturer-Demo-2026`, `auditeur` /
`Auditor-Demo-2026`.

## Déroulé

| # | Durée | Qui | Action | Résultat attendu |
|---|---|---|---|---|
| 1 | 1 min 45 | Arij | Ouvrir http://localhost:3000 : redirection vers `/login`. **Se connecter** en `fabricant`. **Nouveau lot** : code `LOT-2026-700001`, produit 1, quantité 100, pays TN, **Créer le lot**. Sur la fiche du lot, trois **Enregistrer l'opération** : WEAVING sans certificat ; DYEING avec `GOTS-2026-0001` ; SEWING avec `OEKO-2023-0007` | lot créé ; WEAVING enregistrée ; DYEING enregistrée, certificat vérifié ; SEWING refusée : message 422 « certificat OEKO-2023-0007 expiré le 2025-12-31 », rien n'est ajouté à la chaîne ; la timeline montre 2 maillons |
| 2 | 1 min 15 | Arij | **Vérifier l'intégrité** (badge vert), puis dans le terminal : `docker compose exec -T trace-db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < scripts/tamper.sql`, puis de nouveau **Vérifier l'intégrité** | avant : « Chaîne intègre · 2 maillon(s) vérifié(s) » ; `tamper.sql` affiche 1 ligne (`sequence 1`, `"site": "Usine non declaree"`) et `UPDATE 1` ; après : badge rouge « Chaîne corrompue · maillon 1 » |
| 3 | 1 min | Fedi | Ouvrir le lot de démonstration `LOT-2026-001` (liste des lots) : section **Passeport numérique** avec le QR code ; cliquer le lien vers la page publique (`/p/LOT-2026-001`), sans connexion | QR code PNG affiché (URL publique `http://localhost:3000/p/LOT-2026-001`) ; page publique lisible sans compte : produit, pays, étapes, statut |
| 4 | 2 min | Fedi | Créer un lot `LOT-2026-700002` et y enregistrer une opération avec `GOTS-2026-0001` (vérifiée). Terminal : `docker compose stop compliance-service`. Enregistrer trois opérations certifiées. Terminal : `docker compose exec passport-service wget -qO- http://localhost:8081/actuator/circuitbreakers`. Puis `docker compose start compliance-service` | pendant la panne : chaque opération est enregistrée avec « Certificat non vérifié », jamais d'erreur 500 ; la **première prend environ 10 s** (3 tentatives × timeout de connexion, à annoncer), les suivantes sont immédiates ; l'Actuator montre `"state":"OPEN"` ; le service redémarre |
| 5 | 1 min | Fedi puis Arij | Zipkin : **Run Query**, service `api-gateway`, ouvrir la trace d'une opération certifiée (`POST /api/v1/lots/{id}/operations`) | une trace, 4 services (api-gateway, passport-service, compliance-service, trace-service), 11 spans : SOAP puis gRPC |

Total : 7 minutes. Le lot falsifié (étape 2) n'est pas réutilisé ensuite : une chaîne corrompue
refuse toute nouvelle opération, rappel compris (409, limite présentée au bilan).

## Plan B

| Si... | Alors |
|---|---|
| un conteneur n'est pas healthy | `docker compose logs --tail 50 <service>`, puis `docker compose up -d --wait <service>` |
| l'interface ne répond pas | montrer `assets/backup/03-operation-certificat-non-verifie.png`, `05-integrite-corrompue.png`, `06-rappel-refuse-chaine-corrompue.png`, `08-page-publique.png` (captures réelles de l'interface, phase 7) |
| Zipkin ne montre rien | `assets/backup/zipkin-trace.png` (trace réelle : 4 services, 11 spans) |
| Docker est inutilisable | sorties réelles `assets/backup/smoke-test.txt` (41 OK, 0 ÉCHEC) et `assets/backup/demo-panne.txt` (CLOSED, 3 replis, OPEN, HALF_OPEN, CLOSED) ; PDF de secours `TraceChain_Soutenance.pdf` |

Vidéo : non fournie (non enregistrable depuis cet environnement). À enregistrer pendant la
répétition générale avec la Xbox Game Bar de Windows (`Win + Alt + R`) et à placer dans
`assets/backup/demo.mp4`.
