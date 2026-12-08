## Contribution de chaque membre

**Fedi Sayadi (partie A)** : socle commun (contrats OpenAPI, `.proto` et XSD, pom parent,
Compose racine), passport-service (REST, clients gRPC et SOAP, résilience, passeport et QR
code, rappels), compliance-service (SOAP contract-first), Compose de la partie A, collection
Postman et démonstration de panne, chapitres 1, 2, 4 et 6. **Arij Nasr
(partie B)** : trace-service (gRPC, chaîne de hachage, détection de fraude), api-gateway (JWT,
rôles), frontend React, Compose de la partie B, traçage Zipkin, intégration continue,
Testcontainers, démonstration d'intégrité, chapitres 3, 5, 7 et 8 et assemblage du rapport.
Mesure réelle de l'équilibre (code non généré) : 5 215 lignes pour A et 5 071 pour B ; tests
exécutés : 91 pour A et 110 pour B.
