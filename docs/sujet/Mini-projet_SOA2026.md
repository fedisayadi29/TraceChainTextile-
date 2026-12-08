## Mini-projet

## Architecture SOA et Services Web

Dr. Ing. Ghada Feki

17 octobre 2026

## 1. Contexte et objectifs

Ce mini-projet vous demande de concevoir, développer et conteneuriser une application à microservices cloud- native avec Spring Boot 3, en choisissant librement le sujet. Il mobilise l’ensemble du module Architecture SOA et Services Web et prolonge les TP 1 (SOAP), 2 (REST) et 3 (gRPC).

À l’issue du projet, vous serez capables de :

- découper un domaine métier en services autonomes, faiblement couplés et à contrat explicite;

- exposer des services SOAP en contract-first (XSD/WSDL), REST (OpenAPI) et gRPC (.proto), et justifier le choix de chaque style;

- faire communiquer ces services entre eux de façon fiable;

- conteneuriser et orchestrer l’ensemble avec Docker et Docker Compose ;

- appliquer les principes cloud-native : configuration externalisée, services sans état, logs sur la sortie standard, supervision, tolérance aux pannes.

## 2. Énoncé

Chaque groupe choisit son propre domaine métier et le soumet sur une fiche d’une page avant de commencer. Aucun sujet n’est imposé, mais il doit être suffisamment riche pour justifier une architecture à microservices et l’usage des trois styles de services.

## Contenu de la fiche sujet (1 page)

- 1. Titre et description du problème métier, en cinq lignes maximum.

- 2. Liste des microservices envisagés et de leurs responsabilités.

- 3. Pour chaque service, son style (REST, gRPC ou SOAP) et la raison de ce choix.

- 4. Un schéma d’architecture simple (services, base de données, flux d’appels).

## Critères de validité du sujet

- Au moins trois ressources métier distinctes (par exemple client, commande, paiement), réparties entre les services.

- Au moins trois services métier : un exposé en REST, un en gRPC, un en SOAP. Chacun doit avoir une raison d’être technique crédible :

- REST pour l’exposition aux clients web ou mobiles ;

- gRPC pour un échange interne performant ou en flux continu ;

- SOAP pour une interopérabilité avec un partenaire ou un système hérité, simulé si besoin.

- Au moins deux appels réels entre services, utilisant deux protocoles différents.


## 3. Exigences techniques

L’application doit démarrer entièrement avec une seule commande, docker compose up, sur n’importe quelle machine disposant de Docker.

| Domaine | Exigence minimale |
| --- | --- |
| Plateforme | Java 17, Spring Boot 3.3.x, Maven ou Gradle, packages jakarta.* |
|   | Architecture Au moins 3 services métier + 1 API Gateway (Spring Cloud Gateway ou équivalent) ; chaque service possède sa propre base de données ou son propre stockage |
| Service REST | Ressources et URI cohérentes, verbes et codes HTTP corrects, validation des entrées, erreurs gérées par @RestControllerAdvice, spécification OpenAPI disponible, versionnement /api/v1 |
|   | Service gRPC Fichier .proto versionné, au moins un RPC unaire et un RPC en streaming, codes de statut gRPC pertinents, deadline côté client |
|   | Service SOAP Approche contract-first : XSD écrit avant le code, WSDL généré, au moins deux opérations, gestion d’un SOAP Fault |
| Intégration | Au moins deux appels inter-services réels avec deux protocoles différents (par exemple REST vers gRPC, et REST vers SOAP via WebServiceTemplate) |
| Docker | Un Dockerfile par service, en multi-stage ; un docker-compose.yml avec réseau dédié, volumes pour les données, healthcheck et ordre de démarrage |
|   | Configuration Paramètres (URL, ports, identifiants) injectés par variables d’environnement ou fichier .env ; aucun secret en dur dans le dépôt |
| Cloud-native | Services sans état, logs sur la sortie standard, endpoints de santé (Spring Boot Actuator), découverte de services par le DNS de Docker Compose |
| Résilience | Timeout explicite sur tout appel réseau ; au moins un circuit breaker ou retry avec backoff (Resilience4j) avec une méthode de repli |
| Tests | Tests unitaires sur la logique métier ; au moins un test d’intégration par style de service |

Fonctionnalités bonus (valorisées, non obligatoires) : messagerie asynchrone (Kafka ou RabbitMQ) avec un événement publié et consommé ; sécurité JWT ou OAuth2 sur la gateway ; traçage distribué (Micrometer + OpenTelemetry) ; manifestes Kubernetes ; tests de contrat (Pact) ; pipeline CI (GitHub Actions ou GitLab CI) ; Testcontainers.

## 4. Livrables

Tout est remis dans un dépôt Git unique (GitHub ou GitLab), accessible à l’enseignante, avec un historique de commits reflétant le travail de chaque membre.

| Livrable | Contenu attendu |
| --- | --- |
| Dépôt Git | Un dossier par service, un docker-compose.yml à la racine, un .gitignore propre |
| README | Description du sujet, schéma d’architecture, prérequis, commandes de lancement et de test, ports et URL, exemples d’appels |
| Contrats | OpenAPI (REST), fichier .proto (gRPC), XSD et WSDL (SOAP) |
| Collection de tests manuels | Collection Postman ou scripts curl / grpcurl couvrant les scénarios principaux |
| Rapport (8 à 12 pages, PDF) | Problème traité, choix d’architecture et justification de chaque protocole, difficultés rencontrées, limites et pistes d’amélioration |
| Soutenance | Présentation et démonstration en direct de 15 minutes, suivie de 10 minutes de questions individuelles sur papier |


## 5. Grille d’évaluation (sur 20)

Le projet est noté sur 20 points selon huit critères. Pour chaque critère, le niveau atteint détermine la fraction des points obtenue : niveau complet (100 %), partiel (50 % environ) ou insuffisant (0 à 25 %).

| Critère |   | Points Niveau complet | Niveau partiel | Niveau insuffisant |
| --- | --- | --- | --- | --- |
| 1. Conception et découpage en services | 3 | Sujet riche et cohérent ; services autonomes, responsabilités claires ; chaque protocole justifié ; schéma d’architecture exact | Découpage correct mais certains services trop larges ou trop fins ; justification des protocoles superficielle | Découpage arbitraire ou monolithe déguisé ; choix des protocoles non justifiés |
| 2. Service(s) REST | 3 | URI et verbes corrects, codes HTTP justes, validation, erreurs centralisées, OpenAPI fourni et à jour, versionnement | CRUD fonctionnel mais conventions REST partielles ; pas de spécification OpenAPI ou gestion d’erreurs incomplète | API non conforme à REST (verbes dans les URI, tout en 200) ou qui ne fonctionne pas |
| 3. Service gRPC | 2,5 | .proto propre, RPC unaire et streaming opérationnels, statuts gRPC adaptés, deadline utilisée, évolution du contrat pensée | Service fonctionnel mais un seul type de RPC ou erreurs mal traitées | Contrat absent ou service non fonctionnel |
| 4. Service SOAP | 2,5 | XSD écrit avant le code, WSDL généré et valide, au moins deux opérations, SOAP Fault géré | Service SOAP fonctionnel mais contrat dérivé du code, ou une seule opération | Service non fonctionnel ou sans contrat XSD/WSDL |
| 5. Docker et orchestration | 3 | Dockerfiles multi-stage, images légères, Compose complet (réseau, volumes, healthchecks, ordre de démarrage), lancement en une commande sur machine neuve | Conteneurs fonctionnels mais Compose incomplet ou lancement nécessitant des manipulations manuelles | Certains services non conteneurisés ou lancement impossible |
| 6. Cloud-native et résilience | 3 | Configuration externalisée sans secret en dur, services sans état, Actuator, logs standard ; timeout, retry ou circuit breaker avec repli démontrés par une panne simulée | Une seule des deux dimensions bien traitée ; résilience décrite mais non démontrée | Configuration en dur, aucun mécanisme de résilience |
| 7. Qualité du code et tests | 1,5 | Code structuré en couches, lisible, tests unitaires et d’intégration qui passent, historique Git régulier de chaque membre | Tests partiels ; structure correcte mais inégale | Code désorganisé, pas de tests, un seul commit final |
| 8. Documentation et soutenance | 1,5 | README permettant de tout lancer sans aide, rapport clair, démonstration fluide, réponses individuelles justes | Documentation lacunaire ou démonstration hésitante ; réponses partielles | Documentation absente, démonstration qui échoue, membre incapable d’expliquer le projet |
| Total | 20 |   |   |   |

Bonus (jusqu’à +2 points, note plafonnée à 20) : messagerie asynchrone, sécurité JWT/OAuth2, traçage distribué, Kubernetes, tests de contrat, pipeline CI, Testcontainers. Chaque fonctionnalité doit être démontrée, pas seulement mentionnée.

Note individuelle. La note du groupe est ajustée pour chaque membre selon sa contribution visible dans l’historique Git et la qualité de ses réponses lors de la soutenance.
