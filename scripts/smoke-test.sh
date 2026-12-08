#!/usr/bin/env bash
# Test de fumée de bout en bout de TraceChain Textile, uniquement par l'api-gateway (comme le
# frontend), sur la pile démarrée par `docker compose up --build -d` :
#    0. attente de l'état healthy de tous les conteneurs (durée mesurée) ;
#    1. frontend servi, configuration d'exécution ;
#    2. /auth/token (fabricant, auditeur, mauvais mot de passe) ;
#    3. création d'un produit et d'un lot ;
#    4. opérations : sans certificat, certificat valide, expiré, inconnu (SOAP puis gRPC) ;
#    5. timeline (GetHistory en streaming) et intégrité valide (VerifyChain) ;
#    6. falsification (scripts/tamper.sql) sur un second lot, intégrité invalide ;
#    7. passeport et QR code PNG ;
#    8. rappel du lot ;
#    9. route publique du passeport sans jeton ;
#   10. contrôle d'accès 401 / 403 ;
#   11. panne du compliance-service : repli CERTIFICATE_UNVERIFIED, disjoncteur OPEN, redémarrage ;
#   12. traçage distribué : la requête au certificat valide forme une seule trace dans Zipkin.
# Chaque vérification affiche OK ou ÉCHEC avec la cause.
#
# Usage (depuis n'importe quel dossier) :
#   DEMO_MANUFACTURER_PASSWORD=... DEMO_AUDITOR_PASSWORD=... scripts/smoke-test.sh
# Variables facultatives : GATEWAY_URL (http://localhost:8080), FRONTEND_URL (http://localhost:3000),
#   ZIPKIN_URL (http://localhost:9411), COMPOSE (« docker compose »), WAIT_TIMEOUT_S (300),
#   STACK_STARTED_AT (horodatage epoch du lancement de `docker compose up`, pour mesurer le
#   démarrage complet), CERT_VALID, CERT_EXPIRED, CERT_UNKNOWN.
# Dépendances : bash 4+, curl, sed, grep, od, docker compose.
# Code de sortie : 0 si toutes les vérifications sont OK, 1 sinon.
set -uo pipefail
cd "$(dirname "$0")/.."

: "${DEMO_MANUFACTURER_PASSWORD:?mot de passe du compte fabricant attendu dans DEMO_MANUFACTURER_PASSWORD}"
: "${DEMO_AUDITOR_PASSWORD:?mot de passe du compte auditeur attendu dans DEMO_AUDITOR_PASSWORD}"
GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
FRONTEND_URL="${FRONTEND_URL:-http://localhost:3000}"
ZIPKIN_URL="${ZIPKIN_URL:-http://localhost:9411}"
WAIT_TIMEOUT_S="${WAIT_TIMEOUT_S:-300}"
CERT_VALID="${CERT_VALID:-GOTS-2026-0001}"
CERT_EXPIRED="${CERT_EXPIRED:-OEKO-2023-0007}"
CERT_UNKNOWN="${CERT_UNKNOWN:-FAKE-0000}"
read -r -a COMPOSE <<<"${COMPOSE:-docker compose}"
STARTED_AT="${STACK_STARTED_AT:-$(date +%s)}"

PASSED=0
FAILED=0
RESPONSE_FILE="$(mktemp)"
COMPLIANCE_STOPPED=0

# Toujours rendre la main avec un compliance-service démarré
cleanup() {
  if (( COMPLIANCE_STOPPED == 1 )); then "${COMPOSE[@]}" start compliance-service >/dev/null 2>&1; fi
  rm -f "$RESPONSE_FILE"
}
trap cleanup EXIT

section() { printf '\n== %s ==\n' "$1"; }

# check LIBELLÉ ATTENDU OBTENU [CAUSE] : OK si OBTENU == ATTENDU, sinon ÉCHEC avec la cause
check() {
  if [[ $3 == "$2" ]]; then
    printf '  OK     %-58s %s\n' "$1" "$3"
    PASSED=$((PASSED + 1))
  else
    printf '  ÉCHEC  %-58s attendu « %s », obtenu « %s »%s\n' "$1" "$2" "$3" "${4:+ ; $4}"
    FAILED=$((FAILED + 1))
  fi
}

# call MÉTHODE CHEMIN [JETON] [CORPS_JSON] : renseigne STATUS, BODY et CONTENT_TYPE.
# EXTRA_HEADER (facultatif) est ajouté à la requête.
call() {
  local args=(-s -o "$RESPONSE_FILE" -w '%{http_code} %{content_type}' -X "$1" "$GATEWAY_URL$2")
  [[ -n ${3:-} ]] && args+=(-H "Authorization: Bearer $3")
  # Corps passé par fichier : sous Git Bash (Windows), un argument non ASCII (« Défaut ») serait
  # converti dans la page de code locale et arriverait en UTF-8 invalide (400)
  local request_file=''
  if [[ -n ${4:-} ]]; then
    request_file=$(mktemp)
    printf '%s' "$4" >"$request_file"
    args+=(-H 'Content-Type: application/json' --data-binary "@$request_file")
  fi
  [[ -n ${EXTRA_HEADER:-} ]] && args+=(-H "$EXTRA_HEADER")
  local result
  result=$(curl "${args[@]}") || result="000 "
  [[ -n $request_file ]] && rm -f "$request_file"
  STATUS=${result%% *}
  CONTENT_TYPE=${result#* }
  BODY=$(tr -d '\0' <"$RESPONSE_FILE")
}

# value CLÉ : première valeur de la clé dans BODY (texte, nombre, booléen ou null)
value() { sed -n "s/.*\"$1\": *\"\{0,1\}\([^\",}]*\)\"\{0,1\} *[,}]\{0,1\}.*/\1/p" <<<"$BODY" | head -n 1; }

# Cause lisible d'un échec HTTP : titre et détail du ProblemDetail, sinon début du corps
cause() { local d; d=$(value detail); printf 'HTTP %s %s' "$STATUS" "${d:-${BODY:0:160}}"; }

random_hex() { od -An -tx1 -N"$1" /dev/urandom | tr -d ' \n'; }

# login UTILISATEUR MOT_DE_PASSE VARIABLE : place le jeton obtenu dans VARIABLE
login() {
  call POST /auth/token '' "{\"username\":\"$1\",\"password\":\"$2\"}"
  printf -v "$3" '%s' "$(value accessToken)"
  check "jeton $1" "200 yes" "$STATUS $([[ ${!3} == *.*.* ]] && echo yes || echo no)" "$(cause)"
}

create_lot() {
  call POST /api/v1/lots "$MANUFACTURER_TOKEN" "{\"lotCode\":\"$1\",\"productId\":$PRODUCT_ID,\"quantity\":$2,\"originCountry\":\"TN\"}"
  check "lot $1 créé" 201 "$STATUS" "$(cause)"
  LOT_ID=$(value id)
}

operation() { # LOT TYPE SITE [CERTIFICAT]
  local cert=""
  [[ -n ${4:-} ]] && cert=",\"certificateId\":\"$4\""
  call POST "/api/v1/lots/$1/operations" "$MANUFACTURER_TOKEN" "{\"type\":\"$2\",\"site\":\"$3\"$cert}"
}

breaker_state() {
  "${COMPOSE[@]}" exec -T passport-service wget -qO- http://localhost:8081/actuator/circuitbreakers 2>/dev/null \
    | sed -n 's/.*"compliance":{[^}]*"state":"\([A-Z_]*\)".*/\1/p'
}

# ---------------------------------------------------------------------------------------------
section "0. Démarrage : tous les conteneurs healthy"
EXPECTED_SERVICES=$("${COMPOSE[@]}" config --services | sort | tr '\n' ' ')
HEALTHY=""
while true; do
  HEALTH=$("${COMPOSE[@]}" ps --all --format '{{.Service}}={{.Health}}' 2>/dev/null | sort)
  HEALTHY=$(sed -n 's/=healthy$//p' <<<"$HEALTH" | sort | tr '\n' ' ')
  [[ $HEALTHY == "$EXPECTED_SERVICES" ]] && break
  if (( $(date +%s) - STARTED_AT > WAIT_TIMEOUT_S )); then break; fi
  sleep 3
done
ELAPSED=$(( $(date +%s) - STARTED_AT ))
"${COMPOSE[@]}" ps
check "services healthy (${ELAPSED} s)" "$EXPECTED_SERVICES" "$HEALTHY" \
  "état : $(tr '\n' ' ' <<<"$HEALTH")"
if [[ $HEALTHY != "$EXPECTED_SERVICES" ]]; then
  printf '\nPile incomplète après %s s : journaux du premier service en défaut :\n' "$ELAPSED"
  FIRST_BAD=$(grep -v '=healthy$' <<<"$HEALTH" | head -n 1 | cut -d= -f1)
  [[ -n $FIRST_BAD ]] && "${COMPOSE[@]}" logs --tail 40 "$FIRST_BAD"
  printf '\nBilan : %d OK, %d ÉCHEC (arrêt : la pile n’est pas prête).\n' "$PASSED" "$FAILED"
  exit 1
fi

section "1. Frontend"
FRONT=$(curl -s -o /dev/null -w '%{http_code}' "$FRONTEND_URL/") || FRONT=000
check "GET $FRONTEND_URL/" 200 "$FRONT"
CONFIG_JS=$(curl -s "$FRONTEND_URL/config.js") || CONFIG_JS=""
check "config.js désigne la gateway" yes "$(grep -q "$GATEWAY_URL" <<<"$CONFIG_JS" && echo yes || echo no)" "${CONFIG_JS:0:120}"

section "2. Authentification (/auth/token)"
login "${DEMO_MANUFACTURER_USERNAME:-fabricant}" "$DEMO_MANUFACTURER_PASSWORD" MANUFACTURER_TOKEN
login "${DEMO_AUDITOR_USERNAME:-auditeur}" "$DEMO_AUDITOR_PASSWORD" AUDITOR_TOKEN
call POST /auth/token '' '{"username":"fabricant","password":"mot-de-passe-incorrect"}'
check "mauvais mot de passe" 401 "$STATUS"

section "3. Produit et lot"
SUFFIX=$(date +%s | tail -c 7)
call POST /api/v1/products "$MANUFACTURER_TOKEN" "{\"reference\":\"SMK-$SUFFIX\",\"name\":\"Chemise lin\",\"composition\":\"100% lin\"}"
check "produit SMK-$SUFFIX créé" 201 "$STATUS" "$(cause)"
PRODUCT_ID=$(value id)
LOT_CODE="LOT-2026-$SUFFIX"
create_lot "$LOT_CODE" 400
MAIN_LOT=$LOT_ID

section "4. Opérations (SOAP VerifyCertificate puis gRPC RecordEvent)"
operation "$MAIN_LOT" WEAVING "Atelier de tissage - Monastir"
check "sans certificat" 201 "$STATUS" "$(cause)"
TRACE_ID=$(random_hex 16)
EXTRA_HEADER="traceparent: 00-$TRACE_ID-$(random_hex 8)-01" operation "$MAIN_LOT" DYEING "Teinturerie - Ksar Hellal" "$CERT_VALID"
check "certificat valide $CERT_VALID" "201 VERIFIED" "$STATUS $(value certificateStatus)" "$(cause)"
operation "$MAIN_LOT" SEWING "Confection - Sousse" "$CERT_EXPIRED"
check "certificat expiré $CERT_EXPIRED" "422 CERTIFICATE_EXPIRED" "$STATUS $(value reason)" "$(cause)"
operation "$MAIN_LOT" SEWING "Confection - Sousse" "$CERT_UNKNOWN"
check "certificat inconnu $CERT_UNKNOWN" "422 CERTIFICATE_NOT_FOUND" "$STATUS $(value reason)" "$(cause)"

section "5. Timeline et intégrité"
call GET "/api/v1/lots/$MAIN_LOT/timeline" "$AUDITOR_TOKEN"
check "timeline (GetHistory en streaming)" 200 "$STATUS" "$(cause)"
check "2 maillons (les 422 n'ont rien enregistré)" 2 "$(grep -o '"sequence"' <<<"$BODY" | wc -l | tr -d ' ')"
call GET "/api/v1/lots/$MAIN_LOT/integrity" "$AUDITOR_TOKEN"
check "intégrité valide (VerifyChain)" "200 true 2" "$STATUS $(value valid) $(value checkedEvents)" "$(cause)"

section "6. Falsification (scripts/tamper.sql) et détection"
create_lot "LOT-2026-$(( (SUFFIX + 1) % 1000000 ))" 120
TAMPERED_LOT=$LOT_ID
operation "$TAMPERED_LOT" WEAVING "Atelier de tissage - Monastir"
check "maillon 0" 201 "$STATUS" "$(cause)"
operation "$TAMPERED_LOT" DYEING "Teinturerie - Ksar Hellal"
check "maillon 1" 201 "$STATUS" "$(cause)"
call GET "/api/v1/lots/$TAMPERED_LOT/integrity" "$AUDITOR_TOKEN"
check "intégrité avant falsification" true "$(value valid)" "$(cause)"
# tamper.sql vise le lot modifié en dernier dans trace-db, c'est-à-dire celui-ci
TAMPER_OUT=$("${COMPOSE[@]}" exec -T trace-db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <scripts/tamper.sql 2>&1)
printf '%s\n' "$TAMPER_OUT" | sed 's/^/  | /'
check "tamper.sql : maillon 1 du lot $TAMPERED_LOT modifié" yes \
  "$(grep -Eq "^ *$TAMPERED_LOT *\| *1 *\|" <<<"$TAMPER_OUT" && echo yes || echo no)"
call GET "/api/v1/lots/$TAMPERED_LOT/integrity" "$AUDITOR_TOKEN"
check "intégrité invalide, premier maillon corrompu" "false 1" "$(value valid) $(value firstCorruptedIndex)" "$(cause)"

section "7. Passeport et QR code"
call GET "/api/v1/lots/$MAIN_LOT/passport" "$MANUFACTURER_TOKEN"
check "passeport" 200 "$STATUS" "$(cause)"
check "QR : URL publique du lot" yes "$([[ $(value qrPayload) == */p/$LOT_CODE ]] && echo yes || echo no)" "$(value qrPayload)"
QR=$(curl -s -H "Authorization: Bearer $MANUFACTURER_TOKEN" -w '\n%{http_code} %{content_type}' "$GATEWAY_URL/api/v1/lots/$MAIN_LOT/passport/qr" | tail -n 1)
check "QR code PNG" "200 image/png" "$QR"
PNG_MAGIC=$(curl -s -H "Authorization: Bearer $MANUFACTURER_TOKEN" "$GATEWAY_URL/api/v1/lots/$MAIN_LOT/passport/qr" | od -An -c -N4 | tr -d ' ')
check "signature PNG" '211PNG' "$PNG_MAGIC"

section "8. Rappel du lot"
call POST "/api/v1/lots/$MAIN_LOT/recall" "$MANUFACTURER_TOKEN" '{"reason":"Défaut de teinture signalé par la marque"}'
check "rappel créé" 201 "$STATUS" "$(cause)"
call GET "/api/v1/lots/$MAIN_LOT" "$AUDITOR_TOKEN"
check "statut du lot" RECALLED "$(value status)" "$(cause)"

section "9. Route publique (sans jeton)"
call GET "/public/passport/$LOT_CODE"
check "passeport public de $LOT_CODE" "200 true" "$STATUS $(value recalled)" "$(cause)"
check "étapes publiques (2 opérations + RECALL)" 3 "$(grep -o '"type"' <<<"$BODY" | wc -l | tr -d ' ')"

section "10. Contrôle d'accès"
call GET /api/v1/products
check "sans jeton" 401 "$STATUS"
call GET /api/v1/products 'eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.signature-forgee'
check "jeton forgé" 401 "$STATUS"
call POST /api/v1/products "$AUDITOR_TOKEN" '{"reference":"AUD-REF-001","name":"Refusé","composition":"coton"}'
check "écriture par l'auditeur" 403 "$STATUS"
call GET "/api/v1/lots/$MAIN_LOT/integrity" "$AUDITOR_TOKEN"
check "intégrité lue par l'auditeur" 200 "$STATUS"

section "11. Panne du compliance-service : repli et disjoncteur"
create_lot "LOT-2026-$(( (SUFFIX + 2) % 1000000 ))" 80
OUTAGE_LOT=$LOT_ID
"${COMPOSE[@]}" stop compliance-service >/dev/null 2>&1 && COMPLIANCE_STOPPED=1
check "compliance-service arrêté" 1 "$COMPLIANCE_STOPPED"
for step in WEAVING DYEING SEWING; do
  operation "$OUTAGE_LOT" "$step" "Atelier - Sousse" "$CERT_VALID"
  check "$step pendant la panne : repli, pas d'erreur 500" "201 CERTIFICATE_UNVERIFIED" \
    "$STATUS $(value certificateStatus)" "$(cause)"
done
check "disjoncteur compliance" OPEN "$(breaker_state)"
"${COMPOSE[@]}" start compliance-service >/dev/null 2>&1 && COMPLIANCE_STOPPED=0
BACK=no
for _ in $(seq 1 60); do
  if [[ $("${COMPOSE[@]}" ps --format '{{.Health}}' compliance-service 2>/dev/null) == healthy ]]; then BACK=yes; break; fi
  sleep 2
done
check "compliance-service de nouveau healthy" yes "$BACK"

section "12. Traçage distribué (Zipkin)"
SERVICES=""
for _ in $(seq 1 15); do
  TRACE_JSON=$(curl -s "$ZIPKIN_URL/api/v2/trace/$TRACE_ID") || TRACE_JSON=""
  SERVICES=$(grep -o '"serviceName":"[^"]*"' <<<"$TRACE_JSON" | cut -d'"' -f4 | sort -u | tr '\n' ' ')
  [[ $SERVICES == "api-gateway compliance-service passport-service trace-service " ]] && break
  sleep 2
done
printf '  traceId %s : %s span(s)\n' "$TRACE_ID" "$(grep -o '"traceId"' <<<"$TRACE_JSON" | wc -l | tr -d ' ')"
check "une seule trace traverse les 4 services" "api-gateway compliance-service passport-service trace-service " "$SERVICES"
printf '  à voir dans l’interface : %s/zipkin/traces/%s\n' "$ZIPKIN_URL" "$TRACE_ID"

printf '\nBilan : %d OK, %d ÉCHEC (démarrage healthy en %s s).\n' "$PASSED" "$FAILED" "$ELAPSED"
(( FAILED == 0 ))
