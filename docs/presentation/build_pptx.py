"""Génère docs/presentation/TraceChain_Soutenance.pptx (13 slides 16:9, notes du présentateur).

Exécuté par build_slides.sh dans l'image tracechain/slides-tools (python-pptx 1.0.2).
Règles vérifiées avant l'enregistrement : notes de 80 à 120 mots, au plus 6 lignes de texte par
slide, police d'au moins 20 pt, durée totale (slides + démonstration) d'au plus 15 minutes.
Tous les chiffres viennent d'exécutions réelles (voir docs/rapport/notes-difficultes.md).
"""
from pathlib import Path

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.oxml.ns import qn
from pptx.util import Emu, Inches, Pt

HERE = Path(__file__).parent
ASSETS = HERE / "assets"
OUTPUT = HERE / "TraceChain_Soutenance.pptx"

NAVY = RGBColor(0x12, 0x28, 0x4C)       # bleu foncé : titres, bandeaux
AMBER = RGBColor(0xE8, 0x9A, 0x1E)      # accent unique
INK = RGBColor(0x1F, 0x29, 0x37)        # texte courant
MUTED = RGBColor(0x4B, 0x55, 0x63)      # légendes
PALE = RGBColor(0xEE, 0xF2, 0xF8)       # fonds de tuiles et lignes paires
WHITE = RGBColor(0xFF, 0xFF, 0xFF)
RED = RGBColor(0xB9, 0x1C, 0x1C)
GREEN = RGBColor(0x15, 0x80, 0x3D)
TITLE_FONT = "Cambria"
BODY_FONT = "Calibri"
MIN_PT = 20
DEMO_SECONDS = 7 * 60
MAX_TOTAL_SECONDS = 15 * 60

prs = Presentation()
prs.slide_width, prs.slide_height = Inches(13.333), Inches(7.5)
BLANK = prs.slide_layouts[6]
report = []  # (numéro, orateur, secondes, lignes de texte, mots des notes)


def style_run(run, size, bold=False, color=INK, font=BODY_FONT):
    assert size >= MIN_PT, f"police de {size} pt < {MIN_PT} pt"
    run.font.size, run.font.bold, run.font.name = Pt(size), bold, font
    run.font.color.rgb = color


def text_box(slide, left, top, width, height, lines, size=22, color=INK, bold=False,
             align=PP_ALIGN.LEFT, anchor=MSO_ANCHOR.TOP, bullets=False, font=BODY_FONT):
    box = slide.shapes.add_textbox(Inches(left), Inches(top), Inches(width), Inches(height))
    frame = box.text_frame
    frame.word_wrap, frame.vertical_anchor = True, anchor
    for side in ("margin_left", "margin_right", "margin_top", "margin_bottom"):
        setattr(frame, side, Inches(0.05))
    for index, line in enumerate(lines):
        paragraph = frame.paragraphs[0] if index == 0 else frame.add_paragraph()
        paragraph.alignment = align
        paragraph.space_after = Pt(10 if bullets else 4)
        if bullets:
            # Puce ronde ambre, retrait suspendu
            ppr = paragraph._p.get_or_add_pPr()
            ppr.set("marL", str(Inches(0.35)))
            ppr.set("indent", str(-Inches(0.35)))
            color_el = ppr.makeelement(qn("a:buClr"), {})
            srgb = color_el.makeelement(qn("a:srgbClr"), {"val": "E89A1E"})
            color_el.append(srgb)
            ppr.append(color_el)
            ppr.append(ppr.makeelement(qn("a:buChar"), {"char": "•"}))
        style_run(paragraph.add_run(), size, bold, color, font)
        paragraph.runs[0].text = line
    return box


def rect(slide, left, top, width, height, fill, line=None, shape=MSO_SHAPE.RECTANGLE):
    item = slide.shapes.add_shape(shape, Inches(left), Inches(top), Inches(width), Inches(height))
    item.fill.solid()
    item.fill.fore_color.rgb = fill
    if line is None:
        item.line.fill.background()
    else:
        item.line.color.rgb = line
        item.line.width = Pt(1.5)
    item.shadow.inherit = False
    return item


def label(shape, lines, size=20, color=INK, bold=False):
    frame = shape.text_frame
    frame.word_wrap, frame.vertical_anchor = True, MSO_ANCHOR.MIDDLE
    for side in ("margin_left", "margin_right"):
        setattr(frame, side, Inches(0.1))
    for index, line in enumerate(lines):
        paragraph = frame.paragraphs[0] if index == 0 else frame.add_paragraph()
        paragraph.alignment = PP_ALIGN.CENTER
        style_run(paragraph.add_run(), size, bold if index == 0 else False, color)
        paragraph.runs[0].text = line


def picture(slide, path, left, top, max_width, max_height, border=False):
    """Image centrée dans la zone, proportions conservées."""
    with Image.open(path) as image:
        ratio = image.width / image.height
    width = min(max_width, max_height * ratio)
    height = width / ratio
    x, y = left + (max_width - width) / 2, top + (max_height - height) / 2
    pic = slide.shapes.add_picture(str(path), Inches(x), Inches(y), Inches(width), Inches(height))
    if border:
        pic.line.color.rgb = RGBColor(0xCB, 0xD5, 0xE1)
        pic.line.width = Pt(1)
    return pic


def table(slide, left, top, width, rows, col_widths, size=20, row_height=0.55):
    shape = slide.shapes.add_table(len(rows), len(rows[0]), Inches(left), Inches(top),
                                   Inches(width), Inches(row_height * len(rows)))
    grid = shape.table
    for col, ratio in enumerate(col_widths):
        grid.columns[col].width = Emu(int(Inches(width) * ratio))
    for r, values in enumerate(rows):
        grid.rows[r].height = Inches(row_height)
        for c, value in enumerate(values):
            cell = grid.cell(r, c)
            cell.fill.solid()
            cell.fill.fore_color.rgb = NAVY if r == 0 else (PALE if r % 2 == 0 else WHITE)
            cell.vertical_anchor = MSO_ANCHOR.MIDDLE
            for side in ("margin_left", "margin_right"):
                setattr(cell, side, Inches(0.1))
            frame = cell.text_frame
            frame.word_wrap = True
            paragraph = frame.paragraphs[0]
            colour = WHITE if r == 0 else (status_colour(value) if c > 0 else INK)
            style_run(paragraph.add_run(), size, r == 0 or c == 0, colour)
            paragraph.runs[0].text = value
    return shape


def zipkin_spans():
    """Recadre la capture réelle de Zipkin sur l'en-tête de trace et la cascade des 11 spans."""
    target = ASSETS / "zipkin-trace-spans.png"
    with Image.open(ASSETS / "zipkin-trace.png") as image:
        image.crop((0, 64, 1118, 612)).save(target)
    return target


def status_colour(value):
    """Codes HTTP colorés dans les matrices : succès en vert, refus en rouge."""
    if value[:3].isdigit():
        return GREEN if value.startswith("2") else RED
    return INK


def new_slide(title, speaker, seconds, notes, text_lines=0):
    slide = prs.slides.add_slide(BLANK)
    text_box(slide, 0.6, 0.35, 12.1, 0.85, [title], size=34, color=NAVY, bold=True, font=TITLE_FONT)
    rect(slide, 0.6, 1.2, 1.3, 0.07, AMBER)
    words = len(notes.split())
    assert 80 <= words <= 120, f"slide {len(prs.slides)} : notes de {words} mots"
    assert text_lines <= 6, f"slide {len(prs.slides)} : {text_lines} lignes de texte"
    slide.notes_slide.notes_text_frame.text = f"[{speaker}, {seconds} s] {notes}"
    report.append((len(prs.slides), speaker, seconds, text_lines, words))
    return slide


def side(slide, bullets, visual):
    """Texte à gauche (puces), visuel à droite."""
    text_box(slide, 0.6, 1.6, 5.7, 5.4, bullets, size=22, bullets=True)
    visual(6.55, 1.6, 6.2, 5.4)


# ---------------------------------------------------------------- 1. Titre
slide = prs.slides.add_slide(BLANK)
rect(slide, 0, 0, 13.333, 7.5, NAVY)
rect(slide, 0.8, 3.05, 1.6, 0.08, AMBER)
text_box(slide, 0.8, 1.3, 8.2, 1.6, ["TraceChain Textile"], size=54, color=WHITE, bold=True, font=TITLE_FONT)
text_box(slide, 0.8, 3.3, 8.0, 1.4, ["Passeport numérique de produit pour les exportateurs textiles tunisiens"],
         size=26, color=WHITE)
text_box(slide, 0.8, 5.2, 8.2, 1.4, ["Fedi Sayadi et Arij Nasr",
                                     "Architecture SOA et Services Web, Dr. Ing. Ghada Feki"], size=20, color=WHITE)
rect(slide, 9.45, 1.55, 3.1, 3.1, WHITE)
picture(slide, ASSETS / "qr-lot-1.png", 9.6, 1.7, 2.8, 2.8)
text_box(slide, 9.1, 4.8, 3.8, 1.0, ["QR réel du lot LOT-2026-001"], size=20, color=WHITE, align=PP_ALIGN.CENTER)
notes = ("Bonjour. Nous présentons TraceChain Textile, un passeport numérique de produit pour les exportateurs "
         "textiles tunisiens. Le QR code affiché à droite n'est pas une illustration : il a été produit par notre "
         "passport-service pour le lot de démonstration LOT-2026-001, et il ouvre la page publique de ce lot. "
         "Je présente le problème, l'architecture, le choix des protocoles, REST, SOAP et la résilience. Arij "
         "présente ensuite gRPC, la chaîne de hachage, la sécurité, Docker et la qualité. La démonstration en "
         "direct dure environ sept minutes, avant le bilan.")
words = len(notes.split())
assert 80 <= words <= 120, f"slide 1 : notes de {words} mots"
slide.notes_slide.notes_text_frame.text = f"[Fedi, 20 s] {notes}"
report.append((1, "Fedi", 20, 4, words))

# ---------------------------------------------------------------- 2. Problème
slide = new_slide("Le problème : prouver ce qu'on exporte", "Fedi", 40,
                  "Le textile est un pilier des exportations tunisiennes, souvent en sous-traitance pour des marques "
                  "européennes. Avec le règlement écoconception, l'Union européenne prévoit un passeport numérique de "
                  "produit, et le textile fait partie des premières familles visées. L'exportateur devra prouver, lot "
                  "par lot, l'origine des matières, les étapes de fabrication et les certifications. Aujourd'hui, ces "
                  "preuves sont dispersées entre fiches d'atelier, certificats PDF et courriels. Elles sont simplement "
                  "déclaratives : rien n'empêche de modifier un enregistrement après coup, et vérifier un certificat "
                  "auprès de l'organisme reste manuel. C'est ce manque de preuve vérifiable que nous traitons.",
                  text_lines=4)
side(slide, ["Le passeport numérique européen (ESPR) arrive pour le textile",
             "Prouver, lot par lot : origine, étapes, certificats",
             "Aujourd'hui : preuves dispersées",
             "Déclaratives, modifiables, non vérifiées"],
     lambda l, t, w, h: [
         label(rect(slide, l + 0.2, t + 0.2 + i * 1.15, 2.8, 0.85, PALE, NAVY), [name])
         for i, name in enumerate(["Fiches d'atelier", "Certificats PDF", "Courriels"])
     ] + [
         slide.shapes.add_connector(1, Inches(l + 3.0), Inches(t + 0.62 + i * 1.15),
                                    Inches(l + 3.75), Inches(t + 1.77))
         for i in range(3)
     ] + [label(rect(slide, l + 3.75, t + 1.2, 2.3, 1.15, RGBColor(0xFD, 0xE2, 0xE2), RED),
                ["Aucune preuve", "vérifiable"], color=RED)])

# ---------------------------------------------------------------- 3. Solution
slide = new_slide("La solution : une identité numérique par lot", "Fedi", 40,
                  "TraceChain Textile apporte quatre fonctionnalités. Un journal infalsifiable : chaque opération de "
                  "fabrication devient un maillon qui contient l'empreinte SHA-256 du précédent, si bien que toute "
                  "modification après coup est détectée. Des certificats vérifiés automatiquement auprès d'un "
                  "organisme de certification simulé, avec un fonctionnement dégradé quand il est indisponible. Un "
                  "passeport public, consultable par QR code sans aucun compte, par la marque ou le consommateur. "
                  "Enfin, le rappel d'un lot défectueux, visible immédiatement dans le passeport public. Arij "
                  "démontrera la détection de fraude, et je montrerai le passeport public et la panne.",
                  text_lines=4)
tiles = [("Journal infalsifiable", "chaîne SHA-256"), ("Certificats vérifiés", "organisme SOAP"),
         ("Passeport public", "QR code, sans compte"), ("Rappel de lot", "visible publiquement")]
for index, (head, sub) in enumerate(tiles):
    col, row = index % 2, index // 2
    tile = rect(slide, 0.6 + col * 6.2, 1.75 + row * 2.6, 5.9, 2.3, PALE, NAVY, MSO_SHAPE.ROUNDED_RECTANGLE)
    label(tile, [head, sub], size=26, color=NAVY, bold=True)

# ---------------------------------------------------------------- 4. Architecture
slide = new_slide("Architecture : trois services, une passerelle", "Fedi", 45,
                  "Voici l'architecture, reprise du rapport. Trois services métier, chacun avec sa propre base. Le "
                  "passport-service expose l'API REST et orchestre. Le trace-service tient le journal chaîné, en gRPC. "
                  "Le compliance-service simule l'organisme de certification, en SOAP, sur une base H2. Devant eux, "
                  "une api-gateway Spring Cloud Gateway vérifie le jeton JWT et les rôles : c'est le seul point "
                  "d'entrée de l'API, et le frontend React n'appelle qu'elle. Les deux appels inter-services réels "
                  "partent du passport-service : vers trace en gRPC, et vers compliance en SOAP. Tout tourne dans un "
                  "réseau Docker Compose dédié.",
                  text_lines=5)
side(slide, ["3 services métier, chacun sa base",
             "api-gateway : JWT, seul point d'entrée",
             "Frontend React : n'appelle que la gateway",
             "passport → trace en gRPC",
             "passport → compliance en SOAP"],
     lambda l, t, w, h: picture(slide, ASSETS / "architecture.png", l, t - 0.1, w, h + 0.2))

# ---------------------------------------------------------------- 5. Protocoles
slide = new_slide("Pourquoi REST, gRPC et SOAP", "Fedi", 45,
                  "Chaque protocole correspond à une nature d'échange. REST pour le passport-service, parce qu'il est "
                  "consommé par un navigateur et par le public : du JSON lisible, des ressources, des codes HTTP, et "
                  "un contrat OpenAPI. gRPC pour le trace-service, qui n'est appelé que par un autre service : le "
                  "fichier proto génère des stubs typés des deux côtés, le streaming serveur envoie l'historique "
                  "maillon par maillon, et la deadline fait partie du protocole. SOAP pour l'organisme de "
                  "certification, qui représente un partenaire externe hérité : un contrat XSD strict, imposé, et des "
                  "fautes typées. Nous avons aussi dépassé le minimum de l'énoncé : Java 21 et Spring Boot 4.1.2.",
                  text_lines=0)
table(slide, 0.6, 1.65, 12.1,
      [["Protocole", "Service", "Consommateur", "Ce qui justifie le choix"],
       ["REST", "passport", "navigateur, public", "JSON lisible, OpenAPI, codes HTTP"],
       ["gRPC", "trace", "service interne", "typé, streaming serveur, deadline"],
       ["SOAP", "compliance", "partenaire hérité", "contrat XSD imposé, fautes typées"]],
      [0.15, 0.16, 0.24, 0.45], size=22, row_height=0.85)
text_box(slide, 0.6, 5.4, 12.1, 0.8, ["Plateforme : Java 21 et Spring Boot 4.1.2, au-delà du minimum Java 17 / Boot 3.3"],
         size=22, color=NAVY, bold=True)
report[-1] = (*report[-1][:3], 1, report[-1][4])

# ---------------------------------------------------------------- 6. REST et SOAP
slide = new_slide("REST et SOAP : contrats et erreurs", "Fedi", 40,
                  "Côté REST, l'API expose quinze opérations sous le préfixe versionné api v1, avec les bons codes : "
                  "201 avec Location, 204, 400, 404, 409, 422, 503 et 504. Toutes les erreurs passent par un seul "
                  "RestControllerAdvice qui produit un ProblemDetail. Le contrat OpenAPI a été écrit d'abord, et un "
                  "comparateur vérifie qu'il correspond au code : quinze opérations, zéro écart. Côté SOAP, nous avons "
                  "suivi l'ordre contract-first : XSD, classes JAXB générées, WSDL dérivé, puis endpoints. À droite, "
                  "la vraie réponse de la gateway pour un certificat expiré : la faute SOAP typée devient un 422 "
                  "explicite.",
                  text_lines=5)
side(slide, ["REST : 15 opérations sous /api/v1",
             "Codes 201, 204, 400, 404, 409, 422, 503, 504",
             "OpenAPI = code : 15 opérations, 0 écart",
             "SOAP : XSD → JAXB → WSDL → endpoints",
             "Faute typée → 422 explicite"],
     lambda l, t, w, h: (
         label(rect(slide, l, t + 0.3, w, 0.7, NAVY), ["Réponse réelle de la gateway"], color=WHITE),
         text_box(slide, l, t + 1.0, w, 2.55,
                  ["HTTP 422 Unprocessable Entity", "\"title\": \"Certificat refusé\"",
                   "\"reason\": \"CERTIFICATE_EXPIRED\"", "\"detail\": \"certificat OEKO-2023-0007",
                   "  expiré le 2025-12-31\""], size=22, color=INK)))
code_box = slide.shapes[-1]
code_box.fill.solid()
code_box.fill.fore_color.rgb = PALE
code_box.text_frame.margin_left = code_box.text_frame.margin_top = Inches(0.2)

# ---------------------------------------------------------------- 7. Résilience
slide = new_slide("Résilience : la panne ne bloque pas la production", "Fedi", 40,
                  "Chaque appel réseau a un timeout explicite : deadline gRPC de deux secondes, connexion de deux "
                  "secondes et lecture de trois secondes pour SOAP. L'appel SOAP est rejoué trois fois avec un backoff "
                  "exponentiel, autour d'un disjoncteur Resilience4j qui s'ouvre à cinquante pour cent d'échecs et "
                  "reste ouvert trente secondes. Si l'organisme ne répond pas, l'opération est quand même enregistrée, "
                  "avec le statut CERTIFICATE_UNVERIFIED : jamais d'erreur 500. Dans la démonstration Docker, une fois "
                  "le disjoncteur ouvert, le repli prend quatre centièmes de seconde, sans aucun appel SOAP. Je le "
                  "montrerai en arrêtant le conteneur.",
                  text_lines=4)
text_box(slide, 0.6, 1.55, 12.1, 2.6,
         ["Timeout explicite sur chaque appel : gRPC 2 s, SOAP 2 s / 3 s",
          "Retry 3 essais, backoff 200 ms × 2, autour du disjoncteur",
          "Repli : opération enregistrée CERTIFICATE_UNVERIFIED, jamais de 500",
          "Démo Docker : une fois OPEN, repli en 0,04 s sans appel SOAP"], size=22, bullets=True)
picture(slide, ASSETS / "circuit-breaker.png", 0.6, 4.6, 12.1, 2.5)

# ---------------------------------------------------------------- 8. gRPC
slide = new_slide("gRPC : le journal de traçabilité", "Arij", 35,
                  "Je prends le relais avec le trace-service. Son contrat est le fichier trace.proto, dans le paquet "
                  "versionné tracechain.trace.v1. Il définit trois RPC : RecordEvent et VerifyChain en unaire, et "
                  "GetHistory en streaming serveur, qui envoie l'historique maillon par maillon. Chaque appel du "
                  "passport-service porte une deadline de deux secondes ; le canal est ouvert dès le démarrage pour que "
                  "le premier appel ne la dépasse pas. Les erreurs sont des statuts gRPC précis, que le "
                  "passport-service traduit en codes HTTP, comme le montre le tableau. Enfin, reserved et optional "
                  "préparent une évolution vers une version 2.",
                  text_lines=4)
side(slide, ["trace.proto v1 : 3 RPC, code généré",
             "GetHistory en streaming serveur",
             "Deadline 2 s, canal ouvert au démarrage",
             "reserved, optional : prêt pour v2"],
     lambda l, t, w, h: table(slide, l, t + 0.4, w,
                              [["Statut gRPC", "HTTP"], ["INVALID_ARGUMENT", "400"], ["NOT_FOUND", "404"],
                               ["FAILED_PRECONDITION", "409"], ["DEADLINE_EXCEEDED", "504"],
                               ["UNAVAILABLE", "503"]], [0.72, 0.28], size=22, row_height=0.62))

# ---------------------------------------------------------------- 9. Hachage
slide = new_slide("Journal haché : la fraude est détectée", "Arij", 35,
                  "Chaque maillon contient l'empreinte SHA-256 du maillon précédent, de l'identifiant du lot, du type, "
                  "du contenu et de l'horodatage ; le premier maillon part de GENESIS. Pour que deux opérations "
                  "simultanées ne fassent pas bifurquer la chaîne, chaque lot a une ligne de tête verrouillée pendant "
                  "l'écriture : un test lance vingt-quatre écritures en parallèle et la chaîne reste valide. Pendant la "
                  "démonstration, je modifierai directement en base le maillon 1 avec le script tamper.sql. "
                  "VerifyChain recalcule alors son empreinte, la trouve différente et signale le maillon 1. Toute "
                  "nouvelle opération sur ce lot est ensuite refusée avec un 409.",
                  text_lines=4)
text_box(slide, 0.6, 1.55, 12.1, 2.7,
         ["hash = SHA-256(précédent + lot + type + contenu + date), départ GENESIS",
          "Une ligne de tête verrouillée par lot : 24 écritures simultanées, chaîne valide",
          "tamper.sql modifie le maillon 1 : VerifyChain répond valid = false, index 1",
          "Chaîne corrompue : tout nouveau maillon est refusé (409)"], size=22, bullets=True)
picture(slide, ASSETS / "hash-chain.png", 0.6, 4.55, 12.1, 2.6)

# ---------------------------------------------------------------- 10. JWT
slide = new_slide("Sécurité : JWT et rôles sur la gateway", "Arij", 30,
                  "La sécurité est concentrée dans la gateway. Le point d'entrée auth token vérifie un mot de passe "
                  "haché en bcrypt et délivre un jeton HS256 valable soixante minutes, signé par un secret fourni en "
                  "variable d'environnement. Deux rôles : le fabricant écrit et lit, l'auditeur lit et vérifie "
                  "l'intégrité. Sans jeton, ou avec un jeton forgé, la réponse est 401 ; avec un rôle insuffisant, 403, "
                  "toujours en ProblemDetail JSON. La seule route ouverte est le passeport public, pour le QR code. Ce "
                  "tableau est exactement ce que vérifie notre smoke-test sur la pile Docker.",
                  text_lines=4)
side(slide, ["POST /auth/token : jeton HS256, 60 min",
             "bcrypt, secret en variable d'environnement",
             "401 sans jeton ou jeton forgé, 403 sinon",
             "Seule route ouverte : passeport public"],
     lambda l, t, w, h: table(slide, l, t + 0.4, w,
                              [["Action", "Fabricant", "Auditeur", "Sans jeton"],
                               ["Lire un lot", "200", "200", "401"],
                               ["Écrire", "201", "403", "401"],
                               ["Intégrité", "200", "200", "401"],
                               ["Passeport public", "200", "200", "200"]],
                              [0.31, 0.23, 0.23, 0.23], size=20, row_height=0.75))

# ---------------------------------------------------------------- 11. Docker
slide = new_slide("Docker et cloud-native : une seule commande", "Arij", 35,
                  "Chaque service a un Dockerfile multi-stage : Maven compile dans une première étape, l'image finale "
                  "ne contient que le JRE Alpine et le jar, et tourne sous un utilisateur non-root. Le fichier Compose "
                  "définit un réseau dédié, trois volumes nommés, un healthcheck par service et un ordre de démarrage "
                  "par depends_on service_healthy. Toute la configuration vient de variables d'environnement, sans "
                  "secret dans le code. Sur une copie propre du dépôt, avec seulement le fichier env, la commande "
                  "docker compose up build a mis les huit conteneurs en état healthy en soixante-dix secondes, images "
                  "déjà construites.",
                  text_lines=4)
side(slide, ["5 Dockerfiles multi-stage, JRE Alpine, non-root",
             "Réseau dédié, 3 volumes, 8 healthchecks",
             "Démarrage ordonné : service_healthy",
             "Configuration 100 % variables d'environnement"],
     lambda l, t, w, h: [
         label(rect(slide, l + (i % 2) * 3.15, t + 0.1 + (i // 2) * 1.05, 3.0, 0.9,
                    RGBColor(0xDC, 0xF5, 0xE3), GREEN, MSO_SHAPE.ROUNDED_RECTANGLE), [name], size=20, color=INK)
         for i, name in enumerate(["api-gateway", "frontend", "passport-service", "passport-db",
                                   "trace-service", "trace-db", "compliance", "zipkin"])
     ] + [text_box(slide, l, t + 4.4, w, 0.9, ["8/8 healthy en 70 s"], size=24, color=GREEN, bold=True,
                   align=PP_ALIGN.CENTER)])

# ---------------------------------------------------------------- 12. Qualité
slide = new_slide("Qualité, tests et traçage", "Arij", 35,
                  "Côté qualité, les cinq modules sont testés : cent quatre-vingt-deux tests Java et vingt-six tests du "
                  "frontend, sans aucun échec. Il y a des tests unitaires sur la logique métier et au moins un test "
                  "d'intégration par style : MockMvc pour REST, serveur in-process pour gRPC, MockWebServiceClient et "
                  "vrai HTTP pour SOAP. Les tests Testcontainers démarrent un vrai PostgreSQL. Le smoke-test passe "
                  "quarante et une vérifications sur la pile Docker. La capture montre une vraie trace Zipkin : onze "
                  "spans, quatre services, de la gateway jusqu'au SOAP et au gRPC. Le pipeline GitHub Actions est prêt "
                  "mais pas encore exécuté. Place à la démonstration.",
                  text_lines=5)
# Colonne de texte plus étroite : la capture Zipkin reçoit la plus grande place possible
text_box(slide, 0.6, 1.6, 4.4, 5.4, ["182 + 26 tests, 0 échec",
                                     "Testcontainers : PostgreSQL",
                                     "smoke-test : 41 / 41",
                                     "Zipkin : 4 services, 11 spans",
                                     "CI : prête, non exécutée"], size=22, bullets=True)
picture(slide, zipkin_spans(), 5.15, 1.75, 7.6, 5.1, border=True)

# ---------------------------------------------------------------- 13. Bilan
slide = new_slide("Bilan", "Arij", 20,
                  "Pour conclure, quatre chiffres mesurés sur le projet. Huit conteneurs démarrent en une seule "
                  "commande. Deux cent huit tests passent, dont cent quatre-vingt-deux en Java. Le smoke-test valide "
                  "quarante et une vérifications de bout en bout. Une seule trace relie les quatre services Java. "
                  "Nos limites : une chaîne falsifiée refuse aussi le rappel du lot, et RecordEvent n'est pas "
                  "idempotent, ce qui interdit de rejouer l'appel sans risque. Nos pistes : un identifiant de "
                  "requête pour l'idempotence, la signature des maillons prévue en version 2, et OAuth2. Merci, nous "
                  "répondons à vos questions.",
                  text_lines=2)
stats = [("8/8", "conteneurs healthy"), ("208", "tests verts"), ("41/41", "smoke-test"), ("4", "services, 1 trace")]
for index, (value, caption) in enumerate(stats):
    tile = rect(slide, 0.6 + index * 3.1, 1.7, 2.85, 2.3, NAVY, None, MSO_SHAPE.ROUNDED_RECTANGLE)
    label(tile, [value, caption], size=24, color=WHITE)
    tile.text_frame.paragraphs[0].runs[0].font.size = Pt(44)
text_box(slide, 0.6, 4.5, 12.1, 2.4,
         ["Limites : rappel impossible sur chaîne falsifiée, RecordEvent non idempotent",
          "Pistes : request_id, signature des maillons (v2), OAuth2"], size=22, bullets=True)

# ---------------------------------------------------------------- contrôles et enregistrement
total = sum(seconds for _, _, seconds, _, _ in report)
assert len(prs.slides) <= 13, "13 slides maximum"
assert total + DEMO_SECONDS <= MAX_TOTAL_SECONDS, f"durée {total + DEMO_SECONDS} s > 15 min"
prs.save(OUTPUT)
for number, speaker, seconds, lines, words in report:
    print(f"slide {number:2} {speaker:4} {seconds:3} s  lignes={lines}  notes={words} mots")
fedi = sum(s for _, who, s, _, _ in report if who == "Fedi")
print(f"slides : {total // 60} min {total % 60:02d} s (Fedi {fedi} s, Arij {total - fedi} s)"
      f" + démo {DEMO_SECONDS // 60} min = {(total + DEMO_SECONDS) // 60} min {(total + DEMO_SECONDS) % 60:02d} s")
print(f"enregistré : {OUTPUT.name}")
