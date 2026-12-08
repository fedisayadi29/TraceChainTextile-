# Découpage en services

Le système compte trois services métier, une passerelle et une interface web, chacun dans son
propre conteneur. Chaque service métier possède son stockage, auquel aucun autre service
n'accède directement (figure 1 et tableau ci-dessous).

Le découpage suit les frontières de responsabilité et de confiance. Le **journal de
traçabilité** est isolé dans son propre service : sa base n'est modifiable que par lui, ce qui
rend crédible la détection de fraude, et son modèle (une chaîne par lot, écrite en série) est
indépendant du modèle produit/lot. La **vérification de conformité** représente un système
externe qui n'appartient pas à l'exportateur : elle a sa propre base et un contrat imposé.
Le **passport-service** porte le cœur métier visible des utilisateurs et orchestre les deux
appels inter-services : passport vers trace en gRPC (à chaque opération, pour la timeline et
l'intégrité) et passport vers compliance en SOAP (pour chaque opération accompagnée d'un
certificat). Ce sont les deux appels réels, sur deux protocoles différents, exigés par l'énoncé.

La passerelle concentre la sécurité : les services métier ne voient que des requêtes déjà
authentifiées et autorisées, et seule la gateway (port 8080), le frontend (3000) et Zipkin
(9411) sont publiés sur la machine hôte. Les services se trouvent par le DNS de Docker Compose.

![Architecture : flux d'appels, protocoles et stockages. Les quatre services Java exportent aussi leurs spans vers Zipkin.](diagrams/architecture.png){width=78%}

| Composant | Responsabilité | Données |
|------------------------------|---------------------------------------------------------------------------------|-------------------------------------------|
| passport-service (REST) | produits, lots, opérations, passeport et QR code, rappels ; orchestre les deux autres services | Product, Lot, Passport, Recall (PostgreSQL) |
| trace-service (gRPC) | journal chaîné par hachage : ajout d'un maillon, historique, vérification d'intégrité | TraceEvent, tête de chaîne (PostgreSQL) |
| compliance-service (SOAP) | organisme de certification simulé : validité d'un certificat, déclaration d'un fournisseur | Certificate, Supplier (H2 sur volume) |
| api-gateway | point d'entrée unique : routage, JWT, rôles, CORS ; route publique du passeport | aucune (sans état) |
| frontend | interface React ; n'appelle que la gateway | aucune |
