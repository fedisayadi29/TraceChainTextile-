#!/usr/bin/env bash
# Fonctions communes à api-scenarios.sh et demo-panne.sh (à « sourcer », pas à exécuter).
# Dépendances : bash 4+, curl, sed. Aucun secret : mots de passe lus dans l'environnement.

# Séparateur décimal « . » pour printf %.2f, quelle que soit la langue du poste
export LC_NUMERIC=C
GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
CHECKS_FAILED=0
RESPONSE_FILE="$(mktemp)"
trap 'rm -f "$RESPONSE_FILE"' EXIT

# Couleurs seulement si la sortie est un terminal
if [[ -t 1 ]]; then GREEN=$'\e[32m'; RED=$'\e[31m'; BOLD=$'\e[1m'; RESET=$'\e[0m'; else GREEN=''; RED=''; BOLD=''; RESET=''; fi

section() { printf '\n%s== %s ==%s\n' "$BOLD" "$1" "$RESET"; }

# call METHODE CHEMIN [JETON] [CORPS_JSON]
# Renseigne STATUS (code HTTP, 000 si la gateway est injoignable), BODY et SECONDS_TAKEN.
call() {
  local method=$1 path=$2 token=${3:-} body=${4:-}
  local args=(-s -o "$RESPONSE_FILE" -w '%{http_code} %{time_total}' -X "$method" "$GATEWAY_URL$path")
  [[ -n $token ]] && args+=(-H "Authorization: Bearer $token")
  # Corps passé par fichier : sous Git Bash (Windows), un argument non ASCII (« Défaut ») serait
  # converti dans la page de code locale et arriverait en UTF-8 invalide (400)
  local request_file=''
  if [[ -n $body ]]; then
    request_file=$(mktemp)
    printf '%s' "$body" >"$request_file"
    args+=(-H 'Content-Type: application/json' --data-binary "@$request_file")
  fi
  local result
  result=$(curl "${args[@]}") || result='000 0'
  [[ -n $request_file ]] && rm -f "$request_file"
  STATUS=${result%% *}
  SECONDS_TAKEN=${result##* }
  BODY=$(cat "$RESPONSE_FILE")
}

# json_value CLE : valeur (texte, nombre ou booléen) de la clé dans BODY ; tolère le JSON
# compact de la gateway et le JSON indenté de grpcurl (« "cle": valeur »)
json_value() {
  sed -n "s/.*\"$1\": *\"\{0,1\}\([^\",}]*\)\"\{0,1\} *[,}]\{0,1\}.*/\1/p" <<<"$BODY" | head -n 1
}

# check LIBELLE ATTENDU OBTENU : affiche OK / KO et compte les échecs
check() {
  local label=$1 expected=$2 actual=$3
  if [[ $actual == "$expected" ]]; then
    printf '  %s[OK]%s %-62s %s\n' "$GREEN" "$RESET" "$label" "$actual"
  else
    printf '  %s[KO]%s %-62s attendu %s, obtenu %s\n' "$RED" "$RESET" "$label" "$expected" "$actual"
    [[ -n $BODY ]] && printf '       réponse : %s\n' "$BODY"
    CHECKS_FAILED=$((CHECKS_FAILED + 1))
  fi
}

# login UTILISATEUR MOT_DE_PASSE : affiche le jeton (sortie standard)
login() {
  call POST /auth/token '' "{\"username\":\"$1\",\"password\":\"$2\"}"
  if [[ $STATUS != 200 ]]; then
    printf '%sConnexion de %s impossible (HTTP %s) : %s%s\n' "$RED" "$1" "$STATUS" "$BODY" "$RESET" >&2
    exit 1
  fi
  json_value accessToken
}

# summary : bilan et code de sortie (0 si tout est conforme, 1 sinon)
summary() {
  if (( CHECKS_FAILED == 0 )); then
    printf '\n%sBilan : toutes les vérifications sont conformes.%s\n' "$GREEN" "$RESET"
    exit 0
  fi
  printf '\n%sBilan : %d vérification(s) non conforme(s).%s\n' "$RED" "$CHECKS_FAILED" "$RESET"
  exit 1
}
