#!/usr/bin/env bash
# Construit la présentation de soutenance (Docker seulement, sous Windows via Git Bash) :
#   1. image d'outils (python-pptx 1.0.2, LibreOffice Impress, poppler), Dockerfile.slides ;
#   2. schémas du rapport copiés dans assets/ (docs/rapport/diagrams/*.png) ;
#   3. build_pptx.py -> TraceChain_Soutenance.pptx (contrôles : notes, lignes, polices, durée) ;
#   4. LibreOffice -> TraceChain_Soutenance.pdf (PDF de secours) ;
#   5. pdftoppm -> build/slides/*.png pour l'inspection visuelle de chaque slide.
set -euo pipefail
cd "$(dirname "$0")"
TOOLS_IMAGE="tracechain/slides-tools"
export MSYS_NO_PATHCONV=1
WORKDIR="$(pwd -W 2>/dev/null || pwd)"
run_tools() { docker run --rm -v "$WORKDIR:/work" -w /work "$TOOLS_IMAGE" "$@"; }

echo "== 1. Image d'outils"
docker build -q -f Dockerfile.slides -t "$TOOLS_IMAGE" . >/dev/null

echo "== 2. Schémas du rapport"
cp ../rapport/diagrams/architecture.png ../rapport/diagrams/hash-chain.png ../rapport/diagrams/circuit-breaker.png assets/

echo "== 3. Génération du PPTX"
run_tools python build_pptx.py

echo "== 4. PDF de secours"
run_tools soffice --headless --convert-to pdf --outdir /work TraceChain_Soutenance.pptx >/dev/null
run_tools pdfinfo TraceChain_Soutenance.pdf | grep -E '^(Pages|Page size)'

echo "== 5. Images des slides"
rm -rf build/slides && mkdir -p build/slides
run_tools pdftoppm -png -r 60 TraceChain_Soutenance.pdf build/slides/slide
echo "OK : TraceChain_Soutenance.pptx, TraceChain_Soutenance.pdf, build/slides/"
