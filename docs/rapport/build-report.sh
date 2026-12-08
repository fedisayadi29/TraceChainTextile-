#!/usr/bin/env bash
# Construit docs/rapport/Rapport_TraceChain.pdf à partir de docs/rapport/sections/*.md :
#   1. image d'outils (pandoc 3.14 + XeLaTeX + paquets LaTeX + poppler), Dockerfile.report ;
#   2. schémas Mermaid diagrams/*.mmd -> diagrams/*.png (minlag/mermaid-cli) ;
#   3. pandoc -> PDF (A4, 11 pt, marges 2,5 cm, sommaire) ;
#   4. contrôle : pdfinfo, le nombre de pages doit être compris entre 8 et 10 ;
#   5. si PAGES_PNG=1 : chaque page exportée en PNG (pdftoppm) dans build/pages/ pour inspection.
# Seule dépendance sur la machine : Docker (et bash ; sous Windows, Git Bash).
# Code de sortie : 0 si le PDF est produit et compte 8 à 10 pages, 1 sinon.
set -euo pipefail
cd "$(dirname "$0")"

TOOLS_IMAGE="tracechain/report-tools"
MERMAID_IMAGE="minlag/mermaid-cli:12.0.1"
OUTPUT="Rapport_TraceChain.pdf"
MIN_PAGES=8
MAX_PAGES=10

# Chemin du dossier tel que Docker le comprend (Git Bash : C:/... ; ailleurs : chemin POSIX)
host_dir() { pwd -W 2>/dev/null || pwd; }
# Git Bash ne doit pas réécrire les chemins /data passés aux conteneurs
export MSYS_NO_PATHCONV=1
WORKDIR="$(host_dir)"

run_tools() { docker run --rm -v "$WORKDIR:/data" -w /data --entrypoint "$1" "$TOOLS_IMAGE" "${@:2}"; }

echo "== 1. Image d'outils"
# Toujours reconstruite : instantané grâce au cache Docker, et toute modification est prise en compte
docker build -q -f Dockerfile.report -t "$TOOLS_IMAGE" . >/dev/null

echo "== 2. Schémas Mermaid"
for source in diagrams/*.mmd; do
  docker run --rm -v "$WORKDIR:/data" "$MERMAID_IMAGE" \
    -i "/data/$source" -o "/data/${source%.mmd}.png" -b white -s 3 -q
  echo "  $source -> ${source%.mmd}.png"
done

echo "== 3. PDF (pandoc + XeLaTeX)"
mapfile -t SECTIONS < <(ls sections/*.md | sort)
run_tools pandoc "${SECTIONS[@]}" \
  --from markdown+pipe_tables+raw_tex \
  --pdf-engine=xelatex \
  --toc --toc-depth=1 --number-sections \
  --resource-path=. \
  -V lang=fr -V babel-lang=french \
  -V documentclass=article -V fontsize=11pt -V papersize=a4 \
  -V geometry:margin=2.5cm \
  -V colorlinks=true -V linkcolor=black -V urlcolor=blue -V toccolor=black \
  -H sections/preamble.tex \
  -o "$OUTPUT"

echo "== 4. Contrôle du nombre de pages"
PAGES=$(run_tools pdfinfo "$OUTPUT" | sed -n 's/^Pages: *//p')
run_tools pdfinfo "$OUTPUT" | grep -E '^(Pages|Page size|Title)'
if [[ ${PAGES_PNG:-0} == 1 ]]; then
  rm -rf build/pages && mkdir -p build/pages
  run_tools pdftoppm -png -r 90 "$OUTPUT" build/pages/page
  echo "  pages exportées dans docs/rapport/build/pages/"
fi
if (( PAGES < MIN_PAGES || PAGES > MAX_PAGES )); then
  echo "ÉCHEC : $PAGES pages (attendu $MIN_PAGES à $MAX_PAGES)"
  exit 1
fi
echo "OK : $OUTPUT, $PAGES pages (page de garde et sommaire compris)"
