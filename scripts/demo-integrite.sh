#!/usr/bin/env bash
# Démonstration de la détection de fraude par la chaîne hachée du trace-service :
#   1. création d'un lot et de trois opérations (maillons chaînés depuis GENESIS) ;
#   2. vérification d'intégrité : chaîne valide ;
#   3. falsification directe en base (scripts/tamper.sql, maillon 1) ;
#   4. nouvelle vérification : chaîne invalide, indice du maillon corrompu.
#
# Usage (pile démarrée par docker compose up --build) :
#   DEMO_MANUFACTURER_PASSWORD=... scripts/demo-integrite.sh
# Variables facultatives : GATEWAY_URL (défaut http://localhost:8080), COMPOSE (défaut « docker compose »).
# Dépendances : bash 4+, curl, sed, docker compose. Code de sortie : 0 si tout est conforme, 1 sinon.
set -euo pipefail
cd "$(dirname "$0")/.."

: "${DEMO_MANUFACTURER_PASSWORD:?mot de passe du compte fabricant attendu dans DEMO_MANUFACTURER_PASSWORD}"
GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
read -r -a COMPOSE <<<"${COMPOSE:-docker compose}"
FAILED=0
RESPONSE_FILE="$(mktemp)"
trap 'rm -f "$RESPONSE_FILE"' EXIT

section() { printf '\n== %s ==\n' "$1"; }

# call METHODE CHEMIN [CORPS_JSON] : renseigne STATUS et BODY
call() {
  local args=(-s -o "$RESPONSE_FILE" -w '%{http_code}' -X "$1" "$GATEWAY_URL$2")
  [[ -n ${TOKEN:-} ]] && args+=(-H "Authorization: Bearer $TOKEN")
  # Corps passé par fichier : sous Git Bash (Windows), un argument non ASCII serait converti dans
  # la page de code locale et arriverait en UTF-8 invalide
  local request_file=''
  if [[ -n ${3:-} ]]; then
    request_file=$(mktemp)
    printf '%s' "$3" >"$request_file"
    args+=(-H 'Content-Type: application/json' --data-binary "@$request_file")
  fi
  STATUS=$(curl "${args[@]}") || STATUS=000
  [[ -n $request_file ]] && rm -f "$request_file"
  BODY=$(cat "$RESPONSE_FILE")
}

# value CLE : valeur de la clé dans BODY (texte, nombre, booléen ou null)
value() { sed -n "s/.*\"$1\": *\"\{0,1\}\([^\",}]*\)\"\{0,1\} *[,}]\{0,1\}.*/\1/p" <<<"$BODY" | head -n 1; }

check() {
  if [[ $3 == "$2" ]]; then printf '  [OK] %-55s %s\n' "$1" "$3"
  else printf '  [KO] %-55s attendu %s, obtenu %s\n' "$1" "$2" "$3"; FAILED=$((FAILED + 1)); fi
}

section "Connexion et création du lot"
call POST /auth/token "{\"username\":\"${DEMO_MANUFACTURER_USERNAME:-fabricant}\",\"password\":\"$DEMO_MANUFACTURER_PASSWORD\"}"
check "jeton obtenu" 200 "$STATUS"
TOKEN=$(value accessToken)
LOT_CODE="LOT-2026-$(date +%s | tail -c 7)"
call POST /api/v1/lots "{\"lotCode\":\"$LOT_CODE\",\"productId\":1,\"quantity\":250,\"originCountry\":\"TN\"}"
check "lot $LOT_CODE créé" 201 "$STATUS"
LOT_ID=$(value id)

section "Trois opérations de fabrication (gRPC RecordEvent)"
for operation in "WEAVING:Atelier de tissage - Monastir" "DYEING:Teinturerie - Ksar Hellal" "SEWING:Confection - Sousse"; do
  call POST "/api/v1/lots/$LOT_ID/operations" "{\"type\":\"${operation%%:*}\",\"site\":\"${operation#*:}\"}"
  check "${operation%%:*} -> maillon $(value sequence), hash $(value hash | cut -c 1-12)…" 201 "$STATUS"
done

section "Vérification d'intégrité avant falsification (gRPC VerifyChain)"
call GET "/api/v1/lots/$LOT_ID/integrity"
printf '  %s\n' "$BODY"
check "chaîne valide" true "$(value valid)"
check "maillons vérifiés" 3 "$(value checkedEvents)"

section "Falsification en base : scripts/tamper.sql"
"${COMPOSE[@]}" exec -T trace-db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < scripts/tamper.sql

section "Vérification d'intégrité après falsification"
call GET "/api/v1/lots/$LOT_ID/integrity"
printf '  %s\n' "$BODY"
check "chaîne invalide" false "$(value valid)"
check "premier maillon corrompu" 1 "$(value firstCorruptedIndex)"

section "Conséquence : la chaîne refuse tout nouveau maillon"
call POST "/api/v1/lots/$LOT_ID/operations" '{"type":"SHIPPING","site":"Port de Rades"}'
check "nouvelle opération refusée (FAILED_PRECONDITION -> 409)" 409 "$STATUS"

if (( FAILED == 0 )); then printf '\nBilan : fraude détectée sur le maillon 1, toutes les vérifications sont conformes.\n'; exit 0; fi
printf '\nBilan : %d vérification(s) non conforme(s).\n' "$FAILED"
exit 1
