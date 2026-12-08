"""Produit les deux livrables : livrables/tracechain-partie-A-Fedi.zip et tracechain-partie-B-Arij.zip.

Découpage de CLAUDE.md (« Découpage en 2 ZIP ») complété par docs/rapport/notes-choix.md (C66,
C74, C75) : le socle commun est dans les deux archives, les fichiers de A et de B sont disjoints.
Chaque fichier suivi (hors exclusions de .gitignore) doit appartenir à exactement un ensemble,
sinon le script s'arrête. Les deux archives ont la même racine « tracechain/ » : les extraire
l'une après l'autre au même endroit reconstitue le dépôt complet, sans écrasement hors socle.

Usage, depuis la racine du dépôt (Python 3.10+ ; ou dans Docker :
`docker run --rm -v "$PWD:/repo" -w /repo python:3.12-slim-trixie python scripts/package-zips.py`) :
    python scripts/package-zips.py
"""
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "livrables"
PREFIX = "tracechain"

# Équivalent de .gitignore : ce qu'un clone propre ne contient pas
IGNORED_DIRS = {"target", "node_modules", "dist", ".idea", ".vscode", ".settings", "__pycache__",
                ".venv", ".git"}
IGNORED_FILE = re.compile(r"^(\.env|.*\.env\.local|.*\.log|.*\.tsbuildinfo|.*\.iml|\.classpath|\.project"
                          r"|\.DS_Store|Thumbs\.db|.*\.mv\.db|.*\.trace\.db|dependency-reduced-pom\.xml)$")
IGNORED_PATH = re.compile(r"^(docs/(rapport|presentation)/build/|livrables/)")

COMMON = [r"^\.env\.example$", r"^\.gitignore$", r"^CLAUDE\.md$", r"^PROGRESS\.md$", r"^pom\.xml$",
          r"^docker-compose\.yml$", r"^contracts/", r"^docs/sujet/", r"^docs/MATRICE_GRILLE\.md$",
          r"^docs/AUDIT_FINAL\.md$", r"^docs/rapport/notes-(choix|difficultes)\.md$",
          r"^scripts/\.gitattributes$", r"^scripts/smoke-test\.sh$", r"^scripts/package-zips\.py$"]
PART_A = [r"^passport-service/", r"^compliance-service/", r"^compose/compose\.part-a\.yml$", r"^postman/",
          r"^scripts/(demo-panne\.sh|lib-http\.sh|api-scenarios\.sh)$", r"^docs/presentation/",
          r"^docs/rapport/sections/0?[12469][-_]", r"^docs/rapport/diagrams/(architecture|circuit-breaker)\.",
          r"^docs/GIT_WORKFLOW_A\.md$", r"^docs/FAQ_SOUTENANCE_A\.md$"]
PART_B = [r"^trace-service/", r"^api-gateway/", r"^frontend/", r"^compose/compose\.part-b\.yml$", r"^\.github/",
          r"^scripts/(tamper\.sql|demo-integrite\.sh)$", r"^README\.md$",
          r"^docs/rapport/sections/0?[3578][-_]", r"^docs/rapport/sections/(00-entete\.md|preamble\.tex)$",
          r"^docs/rapport/(build-report\.sh|Dockerfile\.report|Rapport_TraceChain\.pdf)$",
          r"^docs/rapport/diagrams/hash-chain\.", r"^docs/GIT_WORKFLOW_B\.md$", r"^docs/FAQ_SOUTENANCE_B\.md$"]


def tracked_files():
    for path in sorted(ROOT.rglob("*")):
        relative = path.relative_to(ROOT).as_posix()
        if (path.is_file() and not set(path.relative_to(ROOT).parts[:-1]) & IGNORED_DIRS
                and not IGNORED_FILE.match(path.name) and not IGNORED_PATH.match(relative)):
            yield relative


def matches(relative, patterns):
    return any(re.search(pattern, relative) for pattern in patterns)


def main():
    sets = {"socle": [], "A": [], "B": []}
    errors = []
    for relative in tracked_files():
        owners = [name for name, patterns in (("socle", COMMON), ("A", PART_A), ("B", PART_B))
                  if matches(relative, patterns)]
        if len(owners) != 1:
            errors.append(f"{relative} : {owners or 'non attribué'}")
        else:
            sets[owners[0]].append(relative)
    if errors:
        sys.exit("Découpage invalide :\n  " + "\n  ".join(errors))
    total = sum(len(files) for files in sets.values())
    print(f"Fichiers suivis : {total} = socle {len(sets['socle'])} + A {len(sets['A'])} + B {len(sets['B'])}")

    OUTPUT.mkdir(exist_ok=True)
    for part, name in (("A", "tracechain-partie-A-Fedi.zip"), ("B", "tracechain-partie-B-Arij.zip")):
        files = sets["socle"] + sets[part]
        with zipfile.ZipFile(OUTPUT / name, "w", zipfile.ZIP_DEFLATED) as archive:
            for relative in sorted(files):
                archive.write(ROOT / relative, f"{PREFIX}/{relative}")
        print(f"{name} : {len(files)} fichiers, {(OUTPUT / name).stat().st_size // 1024} Ko")


if __name__ == "__main__":
    main()
