#!/usr/bin/env bash
# Scénarios API de TraceChain Textile en curl (via l'api-gateway) et grpcurl (trace-service),
# équivalent en ligne de commande de postman/tracechain.postman_collection.json.
#
# Usage (pile démarrée par docker compose up --build) :
#   DEMO_MANUFACTURER_PASSWORD=... DEMO_AUDITOR_PASSWORD=... scripts/api-scenarios.sh
# Variables facultatives : GATEWAY_URL, CERT_VALID, CERT_EXPIRED, CERT_UNKNOWN, SKIP_GRPCURL=1.
# Code de sortie : 0 si tous les résultats sont conformes, 1 sinon.
set -euo pipefail
cd "$(dirname "$0")/.."
# shellcheck source=scripts/lib-http.sh
source scripts/lib-http.sh

: "${DEMO_MANUFACTURER_PASSWORD:?mot de passe du compte fabricant attendu dans DEMO_MANUFACTURER_PASSWORD}"
: "${DEMO_AUDITOR_PASSWORD:?mot de passe du compte auditeur attendu dans DEMO_AUDITOR_PASSWORD}"
CERT_VALID="${CERT_VALID:-GOTS-2026-0001}"
CERT_EXPIRED="${CERT_EXPIRED:-OEKO-2023-0007}"
CERT_UNKNOWN="${CERT_UNKNOWN:-FAKE-0000}"
SUFFIX=$(date +%s | tail -c 7)
LOT_CODE="LOT-2026-$SUFFIX"
REFERENCE="SH-$SUFFIX"

section "Authentification"
MANUFACTURER_TOKEN=$(login "${DEMO_MANUFACTURER_USERNAME:-fabricant}" "$DEMO_MANUFACTURER_PASSWORD")
AUDITOR_TOKEN=$(login "${DEMO_AUDITOR_USERNAME:-auditeur}" "$DEMO_AUDITOR_PASSWORD")
printf '  jetons obtenus pour le fabricant et l’auditeur\n'
call POST /auth/token '' '{"username":"fabricant","password":"mot-de-passe-incorrect"}'
check "POST /auth/token mauvais mot de passe" 401 "$STATUS"

section "Contrôle d'accès"
call GET /api/v1/products
check "GET /api/v1/products sans jeton" 401 "$STATUS"
call GET /api/v1/products 'jeton.invalide.forge'
check "GET /api/v1/products jeton invalide" 401 "$STATUS"
call POST /api/v1/products "$AUDITOR_TOKEN" '{"reference":"AUD-REF-001","name":"Refusé","composition":"coton"}'
check "POST /api/v1/products par l'auditeur" 403 "$STATUS"

section "Produits"
call POST /api/v1/products "$MANUFACTURER_TOKEN" "{\"reference\":\"$REFERENCE\",\"name\":\"Pull laine\",\"composition\":\"100% laine\"}"
check "POST /api/v1/products" 201 "$STATUS"
PRODUCT_ID=$(json_value id)
call GET "/api/v1/products?page=0&size=2&sort=reference,asc" "$MANUFACTURER_TOKEN"
check "GET /api/v1/products paginé" 200 "$STATUS"
call PUT "/api/v1/products/$PRODUCT_ID" "$MANUFACTURER_TOKEN" "{\"reference\":\"$REFERENCE\",\"name\":\"Pull laine col roulé\",\"composition\":\"100% laine\"}"
check "PUT /api/v1/products/$PRODUCT_ID" 200 "$STATUS"
call POST /api/v1/products "$MANUFACTURER_TOKEN" '{"reference":"TSH-COT-001","name":"Doublon","composition":"coton"}'
check "POST /api/v1/products référence en double" 409 "$STATUS"
call POST /api/v1/products "$MANUFACTURER_TOKEN" '{"reference":"ref minuscule","name":"","composition":"x"}'
check "POST /api/v1/products corps invalide" 400 "$STATUS"
call GET /api/v1/products/999999 "$MANUFACTURER_TOKEN"
check "GET /api/v1/products/999999" 404 "$STATUS"
call DELETE /api/v1/products/1 "$MANUFACTURER_TOKEN"
check "DELETE /api/v1/products/1 (produit avec lots)" 409 "$STATUS"
call POST /api/v1/products "$MANUFACTURER_TOKEN" "{\"reference\":\"$REFERENCE-T\",\"name\":\"Temporaire\",\"composition\":\"coton\"}"
TEMP_ID=$(json_value id)
call DELETE "/api/v1/products/$TEMP_ID" "$MANUFACTURER_TOKEN"
check "DELETE /api/v1/products/$TEMP_ID" 204 "$STATUS"

section "Lots"
call POST /api/v1/lots "$MANUFACTURER_TOKEN" "{\"lotCode\":\"$LOT_CODE\",\"productId\":$PRODUCT_ID,\"quantity\":600,\"originCountry\":\"TN\"}"
check "POST /api/v1/lots $LOT_CODE" 201 "$STATUS"
LOT_ID=$(json_value id)
call GET "/api/v1/lots/$LOT_ID" "$AUDITOR_TOKEN"
check "GET /api/v1/lots/$LOT_ID (auditeur)" 200 "$STATUS"
call POST /api/v1/lots "$MANUFACTURER_TOKEN" "{\"lotCode\":\"$LOT_CODE\",\"productId\":$PRODUCT_ID,\"quantity\":1,\"originCountry\":\"TN\"}"
check "POST /api/v1/lots code en double" 409 "$STATUS"
call POST /api/v1/lots "$MANUFACTURER_TOKEN" '{"lotCode":"LOT-2099-000001","productId":999999,"quantity":1,"originCountry":"TN"}'
check "POST /api/v1/lots produit inexistant" 422 "$STATUS"

section "Opérations (SOAP puis gRPC)"
call POST "/api/v1/lots/$LOT_ID/operations" "$MANUFACTURER_TOKEN" '{"type":"WEAVING","site":"Atelier de tissage - Monastir"}'
check "opération sans certificat" 201 "$STATUS"
call POST "/api/v1/lots/$LOT_ID/operations" "$MANUFACTURER_TOKEN" "{\"type\":\"DYEING\",\"site\":\"Teinturerie\",\"certificateId\":\"$CERT_VALID\"}"
check "opération, certificat valide $CERT_VALID" VERIFIED "$(json_value certificateStatus)"
call POST "/api/v1/lots/$LOT_ID/operations" "$MANUFACTURER_TOKEN" "{\"type\":\"SEWING\",\"site\":\"Confection\",\"certificateId\":\"$CERT_EXPIRED\"}"
check "opération, certificat expiré $CERT_EXPIRED (422)" "422 CERTIFICATE_EXPIRED" "$STATUS $(json_value reason)"
call POST "/api/v1/lots/$LOT_ID/operations" "$MANUFACTURER_TOKEN" "{\"type\":\"SEWING\",\"site\":\"Confection\",\"certificateId\":\"$CERT_UNKNOWN\"}"
check "opération, certificat inconnu $CERT_UNKNOWN (422)" "422 CERTIFICATE_NOT_FOUND" "$STATUS $(json_value reason)"

section "Traçabilité et passeport"
call GET "/api/v1/lots/$LOT_ID/timeline" "$AUDITOR_TOKEN"
check "GET timeline (GetHistory en streaming)" 200 "$STATUS"
call GET "/api/v1/lots/$LOT_ID/integrity" "$AUDITOR_TOKEN"
check "GET integrity (VerifyChain)" "200 true" "$STATUS $(json_value valid)"
call GET "/api/v1/lots/$LOT_ID/passport" "$MANUFACTURER_TOKEN"
check "GET passport" 200 "$STATUS"
QR_TYPE=$(curl -s -o /dev/null -w '%{http_code} %{content_type}' -H "Authorization: Bearer $MANUFACTURER_TOKEN" "$GATEWAY_URL/api/v1/lots/$LOT_ID/passport/qr")
check "GET passport/qr" "200 image/png" "$QR_TYPE"

section "Rappel et route publique"
call POST "/api/v1/lots/$LOT_ID/recall" "$MANUFACTURER_TOKEN" '{"reason":"Défaut de teinture détecté par la marque"}'
check "POST recall" 201 "$STATUS"
call POST "/api/v1/lots/$LOT_ID/recall" "$MANUFACTURER_TOKEN" '{"reason":"Second rappel"}'
check "POST recall une seconde fois" 409 "$STATUS"
call GET "/public/passport/$LOT_CODE"
check "GET /public/passport/$LOT_CODE sans jeton" "200 true" "$STATUS $(json_value recalled)"
call GET /public/passport/LOT-2099-999999
check "GET /public/passport inexistant" 404 "$STATUS"

if [[ ${SKIP_GRPCURL:-0} != 1 ]]; then
  section "gRPC direct (grpcurl dans le réseau Compose)"
  # Le port gRPC n'est pas publié : grpcurl tourne dans un conteneur relié à tracechain-net
  GRPCURL=(docker run --rm --network "${TRACECHAIN_NETWORK:-tracechain-net}" fullstorydev/grpcurl:v1.9.3 -plaintext)
  SERVICES=$("${GRPCURL[@]}" trace-service:9090 list)
  check "grpcurl list : service exposé" yes "$(grep -q '^tracechain.trace.v1.TraceService$' <<<"$SERVICES" && echo yes || echo no)"
  BODY=$("${GRPCURL[@]}" -d "{\"lot_id\":\"$LOT_ID\"}" trace-service:9090 tracechain.trace.v1.TraceService/GetHistory)
  check "grpcurl GetHistory : 3 messages (WEAVING, DYEING, RECALL)" 3 "$(grep -c '"event_id"' <<<"$BODY")"
  BODY=$("${GRPCURL[@]}" -d "{\"lot_id\":\"$LOT_ID\"}" trace-service:9090 tracechain.trace.v1.TraceService/VerifyChain)
  check "grpcurl VerifyChain : chaîne valide" true "$(json_value valid)"
fi

summary
