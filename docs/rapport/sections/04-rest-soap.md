# Services REST et SOAP : contrats et erreurs

## REST : le passport-service

L'API expose 15 opérations sur 11 chemins, sous le préfixe versionné `/api/v1` :
CRUD paginé des produits (`GET /products?page&size&sort`), création et lecture des lots,
`POST /lots/{id}/operations` (201 et en-tête `Location`), `GET /lots/{id}/timeline`,
`GET /lots/{id}/integrity`, `GET /lots/{id}/passport` et `/passport/qr` (image PNG produite par
ZXing), `POST /lots/{id}/recall`, et la route publique `GET /public/passport/{lotCode}`. Les
URI nomment des ressources, jamais des actions ; l'opération et le rappel sont des
sous-ressources créées par `POST`.

Les entrées sont des *records* annotés Jakarta Validation (motif `LOT-AAAA-NNN`, code pays sur
deux lettres, quantité positive...), et aucune entité JPA n'est exposée : les réponses sont des
DTO produits par MapStruct. Un `@RestControllerAdvice` unique convertit chaque exception en
**ProblemDetail** (RFC 9457, ex-RFC 7807) et choisit le code juste : 400 (validation, avec la
liste des champs en erreur), 404, 409 (lot déjà rappelé, chaîne corrompue, référence en double),
422 (règle métier : produit inexistant, certificat refusé), 503 (trace-service indisponible),
504 (deadline gRPC dépassée). Réponse réelle de la gateway pour un certificat expiré :

```
HTTP/1.1 422 Unprocessable Entity
Content-Type: application/problem+json
{"detail":"certificat OEKO-2023-0007 expiré le 2025-12-31",
 "instance":"/api/v1/lots/5/operations","status":422,"title":"Certificat refusé",
 "certificateId":"OEKO-2023-0007","reason":"CERTIFICATE_EXPIRED"}
```

Le contrat `contracts/openapi/passport-v1.yaml` (OpenAPI 3.1) a été écrit en premier et sert de
référence. springdoc publie la spécification issue du code (`/v3/api-docs`, Swagger UI), et un
comparateur vérifie l'accord des deux : 15 opérations comparées, 0 écart. Ce contrôle a détecté
pendant l'audit une incohérence réelle entre REST et SOAP : l'identifiant de certificat
n'imposait pas la longueur minimale de 3 caractères exigée par le XSD ; contrat et code ont été
alignés. Le schéma de la base est géré par Flyway, avec un jeu de démonstration (3 produits,
4 lots et leurs opérations).

## SOAP : le compliance-service, contract-first

L'ordre imposé a été suivi à la lettre : (1) `contracts/soap/compliance.xsd` est écrit dès le
socle commun, avant toute ligne de Java ; (2) le plugin `jaxb-maven-plugin` génère les classes
à la compilation (elles ne sont jamais écrites à la main ni commitées) ; (3) le WSDL n'est pas
écrit non plus : `DefaultWsdl11Definition` le dérive du XSD selon les suffixes `Request`,
`Response` et `Fault`, et le publie sur `/ws/compliance.wsdl` ; (4) seulement ensuite, les
endpoints `@PayloadRoot` implémentent les deux opérations, `VerifyCertificate` et
`GetSupplierDeclaration`. Le même fichier XSD, embarqué dans le jar, valide chaque requête et
chaque réponse (`PayloadValidatingInterceptor`).

Les erreurs métier sont des exceptions (`CertificateExpiredFault`, `CertificateNotFoundFault`,
`SupplierNotFoundFault`) traduites par un `SoapFaultMappingExceptionResolver` en faute
`Client`, dont l'élément `detail` porte le type `ComplianceFaultDetail` du contrat. Faute réelle
renvoyée par le conteneur (HTTP 500, indentée pour la lecture) :

```
<SOAP-ENV:Fault>
  <faultcode>SOAP-ENV:Client</faultcode>
  <faultstring xml:lang="fr">certificat OEKO-2023-0007 expiré le 2025-12-31</faultstring>
  <detail><ns2:VerifyCertificateFault xmlns:ns2="https://tracechain.example/compliance/v1">
    <ns2:code>CERTIFICATE_EXPIRED</ns2:code><ns2:reference>OEKO-2023-0007</ns2:reference>
    <ns2:message>certificat OEKO-2023-0007 expiré le 2025-12-31</ns2:message>
  </ns2:VerifyCertificateFault></detail>
</SOAP-ENV:Fault>
```

Côté client, le passport-service appelle le service par un `WebServiceTemplate` avec les mêmes
classes JAXB, désérialise ce détail et produit le 422 montré plus haut. Un certificat connu mais
révoqué n'est pas une faute : la réponse porte `valid=false`, que le client traduit en 422
`CERTIFICATE_REVOKED`. Une erreur rencontrée mérite d'être signalée : avec Spring Boot,
l'annotation `@EnableWs` désactive l'auto-configuration et donc l'enregistrement du servlet
SOAP. Les tests par `MockWebServiceClient`, qui contournent le servlet, passaient quand même ;
seul un test par vrai HTTP (WSDL et aller-retour SOAP) a révélé le problème.
