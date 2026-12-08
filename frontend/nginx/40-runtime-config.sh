#!/bin/sh
# Exécuté par l'entrypoint de l'image nginx avant le démarrage : écrit la configuration
# d'exécution du frontend (URL publique de l'api-gateway) à partir de GATEWAY_PUBLIC_URL.
set -eu

url="${GATEWAY_PUBLIC_URL:-http://localhost:8080}"
case "$url" in
  http://*|https://*) ;;
  *) echo "GATEWAY_PUBLIC_URL invalide (http:// ou https:// attendu) : $url" >&2; exit 1 ;;
esac
# La valeur est insérée dans une chaîne JavaScript : on neutralise \ et "
escaped=$(printf '%s' "$url" | sed 's/\\/\\\\/g; s/"/\\"/g')

mkdir -p /tmp/tracechain
printf 'window.__TRACECHAIN_CONFIG__ = { apiBaseUrl: "%s" };\n' "$escaped" > /tmp/tracechain/config.js
echo "Configuration du frontend : api-gateway = $url"
