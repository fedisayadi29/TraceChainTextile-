# frontend (React + Vite + TypeScript, nginx) : partie B, Arij Nasr

Interface web de TraceChain Textile. Elle appelle **uniquement l'api-gateway**, dont l'URL est
injectée au démarrage du conteneur (aucune URL figée au build).

| Élément | Valeur |
|---------|--------|
| Pile | React 19.3, TypeScript 6.0, Vite 8.4, Vitest 5.1 + Testing Library ; seule dépendance d'exécution en plus de React : `qrcode` (QR de la page publique) |
| Service | nginx non-root (`nginxinc/nginx-unprivileged:1.29-alpine`, uid 101), port 8080 dans le conteneur, publié sur `FRONTEND_PORT` (3000) |
| Configuration | `GATEWAY_PUBLIC_URL` (défaut `http://localhost:8080`) → `/config.js` généré au démarrage |

## Écrans

| Route | Accès | Contenu |
|-------|-------|---------|
| `/login` | public | `POST /auth/token` ; le jeton reste **en mémoire de l'application** (perdu au rechargement, jamais dans `localStorage`) |
| `/lots` | connecté | liste des lots, création (MANUFACTURER) |
| `/products` | connecté | référentiel produits, création (MANUFACTURER) |
| `/lots/{id}` | connecté | opérations (certificat facultatif, mise en évidence de `CERTIFICATE_UNVERIFIED`), timeline, bouton « Vérifier l'intégrité » (badge vert, ou rouge avec le maillon corrompu surligné), rappel (MANUFACTURER), passeport et QR code PNG du passport-service |
| `/p/{lotCode}` | **public** | passeport public via la route publique de la gateway, bandeau de rappel, étapes, QR code de la page elle-même ; accessible directement par URL (cible du QR code) |

- Un écran protégé ouvert sans session redirige vers `/login`.
- Un 401 de la gateway (jeton expiré) déconnecte la session.
- L'auditeur (AUDITOR) ne voit aucun formulaire d'écriture ; la gateway le refuserait de toute
  façon en 403.
- Les erreurs sont affichées à partir du ProblemDetail reçu : titre, statut, détail, erreurs de
  validation par champ, code (`reason`, `grpcStatus`).
- Chaque écran gère un état de chargement ; un rechargement après une action conserve les
  données affichées.

## Architecture

```
src/api/         client HTTP de la gateway (Bearer, ApiError à partir du ProblemDetail), types du contrat, endpoints
src/app/         session en mémoire, routeur minimal (API History), hook useResource, libellés
src/components/  mise en page, badges (statut, certificat, intégrité), affichage des erreurs
src/pages/       écrans ; pages/lot/ : sections de la fiche d'un lot
src/test/        configuration des tests et gateway simulée (createFakeGateway)
nginx/           configuration nginx (routes SPA, /config.js) et script de configuration d'exécution
```

Pas de bibliothèque de routage ni de composants : un routeur d'une cinquantaine de lignes
(`useSyncExternalStore` sur l'historique du navigateur) et une feuille de style à variables
CSS (bleu foncé + un accent).

## Commandes

```bash
npm ci
npm test            # Vitest + Testing Library (jsdom)
npm run lint        # ESLint 10 + typescript-eslint (typé) + règles des hooks React, 0 avertissement toléré
npm run build       # contrôle de types + build de production dans dist/
npm run dev         # développement (gateway attendue sur http://localhost:8080, voir public/config.js)
```

| Fichier de test | Ce qui est vérifié |
|-----------------|--------------------|
| `api/client.test.ts` | jeton Bearer, absence de jeton sur la route publique, ProblemDetail → ApiError, corps non JSON, gateway injoignable (statut 0), 401 → déconnexion |
| `app/router.test.ts` | analyse des 8 formes d'URL |
| `components/Badges.test.tsx` | badge d'intégrité vert / rouge avec le maillon, badge `CERTIFICATE_UNVERIFIED` |
| `pages/LoginPage.test.tsx` | redirection vers la connexion, connexion puis lots, ProblemDetail 401 |
| `pages/lot/TimelineSection.test.tsx` | ordre des maillons, vérification valide (vert), corrompue (rouge + maillon surligné) |
| `App.journey.test.tsx` | parcours complet sur la gateway simulée : connexion, création de lot, opération certifiée (VERIFIED), compliance arrêté (`CERTIFICATE_UNVERIFIED`), timeline, intégrité verte puis rouge après falsification, rappel, page publique sans connexion ; vue auditeur en lecture seule |

La gateway simulée applique les mêmes règles que la vraie (jeton, rôles, ProblemDetail). Les
identifiants de test sont générés à l'exécution.

## Image Docker

Build multi-stage (Node 24 → nginx non-root), contexte = racine du dépôt, exclusions dans
`Dockerfile.dockerignore`.

```bash
docker build -f frontend/Dockerfile -t tracechain/frontend .
docker image ls tracechain/frontend
docker run --rm -d --name tc-front -p 3000:8080 -e GATEWAY_PUBLIC_URL=http://localhost:8080 tracechain/frontend
docker exec tc-front id                              # uid=101(nginx) : non-root
curl -s localhost:3000/config.js                     # URL de la gateway injectée au démarrage
curl -s -o /dev/null -w "%{http_code}\n" localhost:3000/p/LOT-2026-001   # 200 : route SPA servie par index.html
curl -s -o /dev/null -w "%{http_code}\n" localhost:3000/assets/inexistant.js  # 404
docker inspect --format '{{.State.Health.Status}}' tc-front                   # healthy
docker rm -f tc-front
```

## Captures (parcours réel du 2026-12-01)

Captures prises par Edge piloté sur le frontend construit, branché sur la vraie api-gateway et
les vrais passport-service et trace-service, compliance-service arrêté (`docs/captures/`) :
opération enregistrée en `CERTIFICATE_UNVERIFIED`, badge rouge après `scripts/tamper.sql`, rappel
refusé sur chaîne corrompue (409 `FAILED_PRECONDITION`), page publique d'un lot rappelé.
