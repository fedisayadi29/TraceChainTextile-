# compliance-service (SOAP contract-first) : partie A, Fedi Sayadi

Simule un organisme de certification ou l'ERP hérité d'une marque cliente : il vérifie la
validité d'un certificat et renvoie la déclaration d'un fournisseur.

## Contract-first, dans l'ordre
1. Contrat : [contracts/soap/compliance.xsd](../contracts/soap/compliance.xsd), écrit avant tout code.
2. Classes JAXB générées par `jaxb-maven-plugin` (paquet `com.tracechain.soap.compliance.v1`,
   dans `target/generated-sources`, jamais commitées).
3. WSDL généré par `DefaultWsdl11Definition` depuis le XSD : `/ws/compliance.wsdl`.
4. Endpoints `@PayloadRoot` : [ComplianceEndpoint](src/main/java/com/tracechain/compliance/ws/ComplianceEndpoint.java).

Chaque requête et chaque réponse est validée contre le XSD (`PayloadValidatingInterceptor`).

| Élément | Valeur |
|---------|--------|
| Opérations | `VerifyCertificate(certificateId)` → `{certificateId, valid, issuer, expiryDate}` ; `GetSupplierDeclaration(supplierId)` → `{supplierName, country, declaredMaterials, declarationDate}` |
| Fautes (SOAP Client, détail du contrat) | `VerifyCertificateFault` : `CERTIFICATE_EXPIRED` (`CertificateExpiredFault`), `CERTIFICATE_NOT_FOUND` (`CertificateNotFoundFault`) ; `GetSupplierDeclarationFault` : `SUPPLIER_NOT_FOUND` |
| Traduction des fautes | [ComplianceFaultResolver](src/main/java/com/tracechain/compliance/ws/ComplianceFaultResolver.java) (`SoapFaultMappingExceptionResolver` + détail JAXB) |
| Point d'accès / WSDL | `http://compliance-service:8083/ws` / `http://compliance-service:8083/ws/compliance.wsdl` |
| Stockage | H2 fichier `/data/compliance` sur le volume `compliance-data` ; schéma et seed par Flyway |
| Variables | `COMPLIANCE_DB_URL`, `COMPLIANCE_DB_USER`, `COMPLIANCE_DB_PASSWORD`, `COMPLIANCE_LATENCY_MS` (lenteur simulée, 0 par défaut), `ZIPKIN_ENDPOINT`, `TRACING_SAMPLING_PROBABILITY`, `SERVER_PORT` (8083) |
| Couches | `ws/` (endpoint, fautes, latence) → `service/` → `repository/` ; `mapper/` entité → message JAXB |

## Données de démonstration (migration `V2__seed_demo_data.sql`)

| Identifiant | Résultat de `VerifyCertificate` |
|-------------|---------------------------------|
| `GOTS-2026-0001`, `OEKO-2026-0105` | valide (`valid=true`) |
| `GOTS-2024-0042` | révoqué (`valid=false`) → 422 `CERTIFICATE_REVOKED` côté passport |
| `OEKO-2023-0007` | faute `CERTIFICATE_EXPIRED` (expiré le 2025-12-31) |
| autre (ex. `FAKE-0000`) | faute `CERTIFICATE_NOT_FOUND` |

Fournisseurs : `SUP-001` (2 matières), `SUP-002`, `SUP-003` ; tout autre identifiant → `SUPPLIER_NOT_FOUND`.

## Tests
```bash
mvn -f compliance-service/pom.xml test
```
17 tests : règles des certificats (unitaires), latence simulée, requêtes SOAP par
`MockWebServiceClient` (réponses validées contre le XSD partagé, fautes et leur détail,
requête hors schéma rejetée), WSDL publié et aller-retour SOAP réel en HTTP.

## Docker
```bash
docker compose up -d --build compliance-service
docker compose exec compliance-service wget -qO- http://localhost:8083/ws/compliance.wsdl | head
docker compose exec compliance-service id          # utilisateur non-root « tracechain »
COMPLIANCE_LATENCY_MS=5000 docker compose up -d compliance-service   # lenteur simulée
```
