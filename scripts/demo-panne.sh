#!/usr/bin/env bash
# Démonstration de la résilience de l'appel SOAP passport-service -> compliance-service :
#   1. appel nominal (certificat vérifié, disjoncteur CLOSED) ;
#   2. arrêt du compliance-service ;
#   3. opérations certifiées -> repli CERTIFICATE_UNVERIFIED (jamais d'erreur 500),
#      retry puis disjoncteur OPEN lu dans l'Actuator ;
#   4. redémarrage -> HALF_OPEN puis CLOSED, certificats de nouveau vérifiés ;
#   5. lenteur simulée (COMPLIANCE_LATENCY_MS) -> timeouts de lecture puis repli.
#
# Usage (pile démarrée par docker compose up --build) :
#   DEMO_MANUFACTURER_PASSWORD=... scripts/demo-panne.sh
# Variables facultatives : GATEWAY_URL, CERT_VALID, COMPOSE (défaut « docker compose »), SKIP_LATENCY=1.
# Code de sortie : 0 si chaque étape a le résultat attendu, 1 sinon.
set -euo pipefail
cd "$(dirname "$0")/.."
# shellcheck source=scripts/lib-http.sh
source scripts/lib-http.sh

: "${DEMO_MANUFACTURER_PASSWORD:?mot de passe du compte fabricant attendu dans DEMO_MANUFACTURER_PASSWORD}"
read -r -a COMPOSE <<<"${COMPOSE:-docker compose}"
CERT_VALID="${CERT_VALID:-GOTS-2026-0001}"
LATENCY_MS=5000

# Toujours rendre la main avec un compliance-service démarré et sans latence
restore() {
  COMPLIANCE_LATENCY_MS=0 "${COMPOSE[@]}" up -d compliance-service >/dev/null 2>&1 || true
}
trap 'restore; rm -f "$RESPONSE_FILE"' EXIT

# État du disjoncteur « compliance », lu dans l'Actuator du passport-service (port non publié)
breaker() {
  local json
  json=$("${COMPOSE[@]}" exec -T passport-service wget -qO- http://localhost:8081/actuator/circuitbreakers)
  BREAKER_STATE=$(sed -n 's/.*"compliance":{[^}]*"state":"\([A-Z_]*\)".*/\1/p' <<<"$json")
  BREAKER_LINE=$(sed -n 's/.*"compliance":{\([^}]*\)}.*/\1/p' <<<"$json" | tr -d '"' | tr ',' ' ')
  printf '  disjoncteur compliance : %s\n' "$BREAKER_LINE"
}

# Attend que le compliance-service réponde à son healthcheck (max ~90 s)
wait_compliance_healthy() {
  for _ in $(seq 1 45); do
    if "${COMPOSE[@]}" exec -T compliance-service wget -qO- http://localhost:8083/actuator/health 2>/dev/null | grep -q '"status":"UP"'; then
      printf '  compliance-service UP\n'
      return 0
    fi
    sleep 2
  done
  printf '  %scompliance-service toujours indisponible%s\n' "$RED" "$RESET"
  return 1
}

operation() {
  call POST "/api/v1/lots/$LOT_ID/operations" "$TOKEN" "{\"type\":\"$1\",\"site\":\"$2\",\"certificateId\":\"$CERT_VALID\"}"
  printf '  -> HTTP %s, certificateStatus=%s, %.2f s\n' "$STATUS" "$(json_value certificateStatus)" "$SECONDS_TAKEN"
}

section "Préparation : connexion et lot de démonstration"
TOKEN=$(login "${DEMO_MANUFACTURER_USERNAME:-fabricant}" "$DEMO_MANUFACTURER_PASSWORD")
LOT_CODE="LOT-2026-$(date +%s | tail -c 7)"
call POST /api/v1/lots "$TOKEN" "{\"lotCode\":\"$LOT_CODE\",\"productId\":1,\"quantity\":100,\"originCountry\":\"TN\"}"
check "création du lot $LOT_CODE" 201 "$STATUS"
LOT_ID=$(json_value id)

section "1. Appel nominal"
operation WEAVING "Atelier de tissage - Monastir"
check "certificat $CERT_VALID vérifié" "201 VERIFIED" "$STATUS $(json_value certificateStatus)"
breaker
check "disjoncteur fermé" CLOSED "$BREAKER_STATE"

section "2. Panne : docker compose stop compliance-service"
"${COMPOSE[@]}" stop compliance-service

section "3. Opérations certifiées pendant la panne"
for step in DYEING SEWING QUALITY_CHECK; do
  operation "$step" "Atelier - Sousse"
  check "$step enregistrée en repli (pas d'erreur 500)" "201 CERTIFICATE_UNVERIFIED" "$STATUS $(json_value certificateStatus)"
  breaker
done
check "disjoncteur ouvert après les échecs répétés" OPEN "$BREAKER_STATE"
printf '  (la dernière opération est repliée immédiatement : plus aucun appel SOAP tant que le disjoncteur est ouvert)\n'

section "4. Retour à la normale : docker compose start compliance-service"
"${COMPOSE[@]}" start compliance-service
wait_compliance_healthy
printf '  attente de la fin de la période OPEN (30 s) : passage automatique en HALF_OPEN\n'
for _ in $(seq 1 25); do
  breaker >/dev/null
  [[ $BREAKER_STATE != OPEN ]] && break
  sleep 2
done
breaker
check "disjoncteur semi-ouvert" HALF_OPEN "$BREAKER_STATE"
operation SHIPPING "Port de Rades"
check "certificat de nouveau vérifié" "201 VERIFIED" "$STATUS $(json_value certificateStatus)"
operation QUALITY_CHECK "Laboratoire qualité"
breaker
check "disjoncteur refermé après 2 appels d'essai réussis" CLOSED "$BREAKER_STATE"

if [[ ${SKIP_LATENCY:-0} != 1 ]]; then
  section "5. Lenteur : COMPLIANCE_LATENCY_MS=$LATENCY_MS (timeout de lecture 3 s)"
  COMPLIANCE_LATENCY_MS=$LATENCY_MS "${COMPOSE[@]}" up -d compliance-service
  wait_compliance_healthy
  operation QUALITY_CHECK "Laboratoire qualité"
  check "réponse trop lente -> repli après 3 tentatives" "201 CERTIFICATE_UNVERIFIED" "$STATUS $(json_value certificateStatus)"
  check "durée bornée par les timeouts (3 x 3 s + backoff), bien avant 3 x 5 s" yes \
    "$(awk -v s="$SECONDS_TAKEN" 'BEGIN { print (s >= 9 && s < 13) ? "yes" : "no" }')"
  section "Remise en état : COMPLIANCE_LATENCY_MS=0"
  restore
  wait_compliance_healthy
fi

summary
