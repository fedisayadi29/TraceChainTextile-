\needspace{16\baselineskip}

# Choix des protocoles et de la plateforme

## Un protocole par nature d'échange

| | REST (passport-service) | gRPC (trace-service) | SOAP (compliance-service) |
|-------------------|-------------------------------|----------------------------------|----------------------------------|
| Consommateur | navigateur, public, marque | passport-service (interne) | passport-service, comme un partenaire externe |
| Contrat | OpenAPI 3.1 (`passport-v1.yaml`) | `.proto` (proto3), code généré | XSD écrit d'abord, WSDL généré |
| Format, transport | JSON sur HTTP/1.1 | Protobuf binaire sur HTTP/2 | XML (enveloppe SOAP 1.1) sur HTTP |
| Erreurs | codes HTTP + ProblemDetail (RFC 9457) | statuts gRPC (NOT_FOUND...) | SOAP Fault avec détail typé |
| Point fort utilisé | lisible par tout client web | streaming serveur, deadline native | validation stricte, interopérabilité |

**REST pour l'exposition.** Le passport-service est appelé par un navigateur et par le public
(page du QR code). REST s'appuie sur ce que tout client HTTP comprend : ressources adressables
(`/api/v1/lots/{id}`), verbes à sémantique connue, codes de statut. Le JSON est lisible et
débogable sans outil, et le contrat OpenAPI sert à la fois de documentation (Swagger UI) et de
référence vérifiable : la spécification produite par le code est comparée au contrat (0 écart).

**gRPC pour l'échange interne.** Le journal de traçabilité n'est appelé que par un autre service
Java ; aucune contrainte de navigateur ne s'applique. Le `.proto` produit des stubs typés des
deux côtés : un champ mal nommé ou mal typé est une erreur de compilation, pas une erreur à
l'exécution. Le message Protobuf est binaire et compact, et HTTP/2 multiplexe les appels sur
une même connexion. Surtout, `GetHistory` exploite le **streaming serveur** : l'historique d'un
lot est envoyé maillon par maillon, sans construire une réponse unique de taille non bornée.
La **deadline** fait partie du protocole et se propage au serveur, qui sait quand abandonner.

**SOAP pour l'interopérabilité héritée.** L'organisme de certification représente un système
qui n'appartient pas à l'exportateur ; ce type de partenaire (organisme, ERP de marque) expose
encore couramment des services SOAP, avec un contrat imposé. En **contract-first**, le XSD est
la source de vérité : les classes Java en sont générées, le WSDL en est dérivé, et chaque
message est validé contre les types du schéma (motif d'un identifiant de certificat, code pays
sur deux lettres). Le **SOAP Fault** standardise les erreurs métier et porte un détail typé
(`CERTIFICATE_EXPIRED`, `CERTIFICATE_NOT_FOUND`) que le client exploite.

## Java 21 et Spring Boot 4.1.2 plutôt que Java 17 et Boot 3.3

L'énoncé fixe un *minimum* : Java 17 et Spring Boot 3.3.x. Nous l'avons dépassé pour trois
raisons. Java 21 est la version LTS courante, et Spring Boot 4 en est la génération actuelle,
sur Spring Framework 7 et Jakarta EE 11 : partir sur une branche plus ancienne aurait voulu dire
livrer un projet neuf sur une base déjà ancienne. Boot 4.1 apporte ensuite le **support officiel
de Spring gRPC** (auto-configuration du serveur et des clients, `@GrpcAdvice` pour traduire les
exceptions en statuts) ; la bibliothèque communautaire utilisée avec Boot 3 n'est pas compatible
avec Boot 4, et nous évitons ainsi une dépendance tierce sur le cœur du protocole. Enfin, les
starters modulaires de Boot 4 (Flyway, Actuator, Web Services, tests ont chacun leur starter)
rendent explicite ce que chaque service embarque. Le coût de ce choix est réel : documentation
et exemples moins nombreux, noms d'artefacts et de propriétés changés. Chaque dépendance a donc
été vérifiée par une résolution Maven réelle (chapitre 8).
