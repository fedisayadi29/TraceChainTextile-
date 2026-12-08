# Résilience et démonstration de panne

## Timeouts sur chaque appel réseau

| Appel | Mécanisme | Valeur |
|-----------------------------------|----------------------------------------------------------|--------------------|
| navigateur vers gateway | `AbortSignal.timeout` (client du frontend) | 20 s |
| gateway vers passport-service | Spring Cloud Gateway : délais de connexion et de réponse | 2 s / 15 s |
| passport vers trace (gRPC) | `withDeadlineAfter` à chaque appel | 2 s |
| passport vers compliance (SOAP) | `JdkHttpClientMessageSender` du `WebServiceTemplate` | 2 s / 3 s (lecture) |
| services vers leur base | pool Hikari : `connection-timeout` | 5 s |
| services vers Zipkin | export des spans : délais de connexion et de lecture | 1 s / 10 s |

Toutes ces valeurs sont des variables d'environnement avec une valeur par défaut explicite.
L'audit final a montré que trois appels (navigateur, base, Zipkin) reposaient sur des délais
implicites ; ils ont été rendus explicites.

## Retry, circuit breaker et repli sur l'appel SOAP

L'appel `VerifyCertificate` est protégé par Resilience4j 2.4.0, utilisé par programmation :
un **Retry** (3 tentatives, attente de 200 ms doublée à chaque essai) entoure un
**CircuitBreaker** (fenêtre de 10 appels, ouverture à 50 % d'échecs après au moins 5 appels,
30 s en état ouvert, 2 appels d'essai). Seules les erreurs techniques comptent comme échecs : un
certificat refusé par l'organisme (faute SOAP métier) n'est ni rejoué ni compté. Quand les
tentatives sont épuisées, ou que le disjoncteur est ouvert, le **repli** enregistre quand même
l'opération dans la chaîne avec le statut `CERTIFICATE_UNVERIFIED` : la production n'est pas
bloquée par l'organisme, et l'absence de vérification reste visible dans le passeport.

![États du circuit breaker de l'appel SOAP et transitions configurées](diagrams/circuit-breaker.png){width=100%}

## Démonstration de panne (sortie réelle de `scripts/demo-panne.sh`, condensée, pile Docker)

Le script arrête le compliance-service avec `docker compose stop`, enchaîne des opérations
certifiées, lit l'état du disjoncteur dans l'Actuator, redémarre le service puis simule une
lenteur de 5 s (`COMPLIANCE_LATENCY_MS=5000`) :

```
1. nominal          201 VERIFIED                0.05 s   state:CLOSED
2. docker compose stop compliance-service
3. DYEING           201 CERTIFICATE_UNVERIFIED  9.67 s   failedCalls:3  state:CLOSED
   SEWING           201 CERTIFICATE_UNVERIFIED  0.64 s   failureRate:100.0%  state:OPEN
   QUALITY_CHECK    201 CERTIFICATE_UNVERIFIED  0.04 s   notPermittedCalls:2  state:OPEN
4. docker compose start compliance-service, attente 30 s   state:HALF_OPEN
   SHIPPING         201 VERIFIED                0.26 s   (second essai : state:CLOSED)
5. lenteur 5 s      201 CERTIFICATE_UNVERIFIED  9.66 s
Bilan : toutes les vérifications sont conformes.
```

Aucune erreur 500 n'apparaît. La première opération pendant la panne prend 9,67 s : le conteneur
arrêté n'est plus résolu par le DNS de Compose, et chacune des trois tentatives attend le
timeout de connexion. Dès que le disjoncteur s'ouvre, le repli est immédiat (0,04 s), sans
aucun appel SOAP. Face à la lenteur, le délai reste borné par les timeouts (3 × 3 s plus le
backoff), bien en deçà des 3 × 5 s qu'imposerait un service lent.
