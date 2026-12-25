"""Trainingsdaten für die Figurenerkennung: Feldkacheln aus freien lichess-Figurensätzen.

Aufruf:  python3 daten.py cache            # SVG laden und rendern -> /tmp/ml/cache
         python3 daten.py bauen            # Trainings-/Validierungskacheln -> /tmp/ml/*.npy
         python3 daten.py bauen_alle       # Zusatzkacheln merida/pirouetti/fantasy (Endmodell)
         python3 daten.py kontakt          # Kontaktbogen zur Sichtprüfung
"""
import io
import os
import sys
import urllib.request
from multiprocessing import Pool
from pathlib import Path

import cv2
import numpy as np

cv2.setNumThreads(1)

TMP = Path(os.environ.get("ML_TMP", "/tmp/ml"))
CACHE = TMP / "cache"
# fester Stand von lichess-org/lila, damit Sätze und Lizenzangaben nachvollziehbar bleiben
COMMIT = "be9e03bad3b2f87016c8da2678920d87bda676e1"
URL = "https://raw.githubusercontent.com/lichess-org/lila/{}/public/piece/{}/{}{}.svg"

# Gewicht = relative Häufigkeit beim Ziehen der Kacheln (ungewöhnliche Sätze niedrig)
TRAIN_SAETZE = {"cburnett": 2.0, "chessnut": 1.5, "mpchess": 1.3, "spatial": 1.2, "celtic": 1.2,
                "rhosgfx": 1.0, "pixel": 0.6, "kiwen-suwi": 0.35, "firi": 0.35}
# Messsätze für die Verallgemeinerung; nur das ausgelieferte Endmodell (bauen_alle) lernt auch aus ihnen
HOLDOUT = ["merida", "pirouetti", "fantasy"]
ALLE = list(TRAIN_SAETZE) + HOLDOUT

FIGUREN = "PNBRQK"  # Klasse 1..6 weiß, 7..12 schwarz, 0 leer
KLASSEN = ["leer"] + list(FIGUREN) + list(FIGUREN.lower())

# Brettfarben (hell, dunkel) als RGB, an verbreitete Themen angelehnt
THEMEN = [((240, 217, 181), (181, 136, 99)), ((238, 238, 210), (118, 150, 86)), ((222, 227, 230), (140, 162, 173)),
          ((232, 235, 239), (125, 135, 150)), ((255, 255, 221), (134, 166, 102)), ((234, 233, 210), (75, 115, 153)),
          ((220, 220, 220), (171, 171, 171)), ((255, 255, 255), (130, 130, 130)), ((236, 236, 236), (193, 193, 193)),
          ((240, 217, 183), (148, 111, 81)), ((159, 144, 176), (125, 74, 141)), ((237, 203, 165), (216, 164, 109)),
          ((200, 200, 200), (90, 90, 90)), ((243, 243, 244), (106, 155, 65)), ((173, 189, 143), (111, 143, 79))]


# ---------------------------------------------------------------- Rendern
def cache_bauen():
    import cairosvg
    CACHE.mkdir(parents=True, exist_ok=True)
    for satz in ALLE:
        ziel = CACHE / f"{satz}.npy"
        if ziel.exists():
            continue
        bilder = []
        for farbe in "wb":
            for f in FIGUREN:
                svg = urllib.request.urlopen(URL.format(COMMIT, satz, farbe, f), timeout=60).read()
                png = cairosvg.svg2png(bytestring=svg, output_width=256, output_height=256)
                a = cv2.imdecode(np.frombuffer(png, np.uint8), cv2.IMREAD_UNCHANGED)
                a = cv2.cvtColor(a, cv2.COLOR_BGRA2RGBA)
                al = a[..., 3:].astype(np.uint16)
                a[..., :3] = (a[..., :3] * al // 255).astype(np.uint8)  # vormultipliziert
                bilder.append(a)
        np.save(ziel, np.stack(bilder))
        print("gerendert", satz, flush=True)


_glyphen = {}


def glyphe(satz, klasse, groesse):
    """Figur (RGBA vormultipliziert) aus der passenden Mip-Stufe."""
    if satz not in _glyphen:
        a = np.load(CACHE / f"{satz}.npy")
        _glyphen[satz] = {256: list(a), 128: [cv2.resize(x, (128, 128), interpolation=cv2.INTER_AREA) for x in a],
                          64: [cv2.resize(x, (64, 64), interpolation=cv2.INTER_AREA) for x in a]}
    stufe = 64 if groesse <= 64 else 128 if groesse <= 128 else 256
    return _glyphen[satz][stufe][klasse - 1]


# ---------------------------------------------------------------- Hintergrund
def zufallsfarbe(rng, lo=0, hi=256):
    return tuple(int(v) for v in rng.integers(lo, hi, 3))


def thema(rng):
    if rng.random() < 0.6:
        h, d = THEMEN[rng.integers(len(THEMEN))]
        j = rng.integers(-12, 13, 3)
        return (np.clip(np.array(h) + j, 0, 255).astype(np.uint8),
                np.clip(np.array(d) + j, 0, 255).astype(np.uint8))
    farbton = rng.integers(0, 180)
    s = rng.integers(0, 170)
    vh = rng.integers(175, 256)
    vd = rng.integers(70, max(90, vh - 45))
    hsv = np.uint8([[[farbton, s // 2, vh], [farbton, s, vd]]])
    c = cv2.cvtColor(hsv, cv2.COLOR_HSV2RGB)[0]
    return c[0], c[1]


def textur(rng, h, w, farbe, art):
    """Einfarbig, Verlauf, Holzmaserung oder Marmorrauschen."""
    bild = np.empty((h, w, 3), np.uint8)
    bild[:] = farbe
    if art == 0:
        return bild
    if art == 1:
        k = rng.integers(2, 4, 2)
        r = rng.integers(-28, 29, (k[0], k[1])).astype(np.float32)
    elif art == 2:  # Holz: stark in eine Richtung gestrecktes Rauschen
        r = rng.integers(-30, 31, (int(rng.integers(12, 40)), int(rng.integers(2, 5)))).astype(np.float32)
        if rng.random() < 0.3:
            r = r.T
    else:
        r = rng.integers(-24, 25, (int(rng.integers(5, 14)),) * 2).astype(np.float32)
    r = cv2.resize(r, (w, h), interpolation=cv2.INTER_CUBIC)
    r3 = cv2.merge([r, r, r])
    return cv2.add(bild, r3, dtype=cv2.CV_8U)


def mischen(bild, farbe, maske_alpha):
    """Farbe mit 8-Bit-Alphamaske einblenden (in place)."""
    a = maske_alpha[..., None].astype(np.uint16)
    bild[:] = ((bild * (255 - a) + np.array(farbe, np.uint16) * a + 127) // 255).astype(np.uint8)


def flaeche(bild, y0, y1, x0, x1, farbe, alpha):
    ausschnitt = bild[y0:y1, x0:x1]
    if ausschnitt.size:
        voll = np.empty_like(ausschnitt)
        voll[:] = farbe
        bild[y0:y1, x0:x1] = cv2.addWeighted(ausschnitt, 1 - alpha, voll, alpha, 0)


HERVOR = [(255, 255, 0), (155, 199, 0), (20, 85, 30), (0, 155, 199), (247, 236, 90), (255, 170, 0),
          (235, 97, 80), (100, 110, 220), (170, 80, 200), (255, 60, 60)]


def hervorhebung(rng, bild, y0, x0, s):
    art = rng.random()
    if art < 0.75:  # letzter Zug / Auswahl
        farbe = HERVOR[rng.integers(len(HERVOR))] if rng.random() < 0.8 else zufallsfarbe(rng)
        flaeche(bild, y0, y0 + s, x0, x0 + s, farbe, float(rng.uniform(0.25, 0.75)))
    elif art < 0.92:  # Schach: roter radialer Verlauf
        yy, xx = np.ogrid[-1:1:s * 1j, -1:1:s * 1j]
        m = (np.clip(1.25 - np.sqrt(xx * xx + yy * yy), 0, 1) * 255).astype(np.uint8)
        mischen(bild[y0:y0 + s, x0:x0 + s], (255, 0, 0), m)
    else:  # Rahmen um das Feld
        d = max(1, int(s * rng.uniform(0.03, 0.08)))
        cv2.rectangle(bild, (x0 + d // 2, y0 + d // 2), (x0 + s - 1 - d // 2, y0 + s - 1 - d // 2),
                      HERVOR[rng.integers(len(HERVOR))] if rng.random() < 0.7 else (255, 255, 255), d)


def zugmarke(rng, bild, cy, cx, s, ring):
    """Punkt (leeres Feld) oder Ring (Schlagfeld) für legale Züge."""
    m = np.zeros(bild.shape[:2], np.uint8)
    a = int(rng.uniform(50, 190))
    if ring:
        d = max(1, int(s * rng.uniform(0.06, 0.12)))
        cv2.circle(m, (cx, cy), int(s * 0.5 - d / 2), a, d, cv2.LINE_AA)
    else:
        cv2.circle(m, (cx, cy), max(2, int(s * rng.uniform(0.11, 0.2))), a, -1, cv2.LINE_AA)
    farbe = (0, 0, 0) if rng.random() < 0.5 else (20, 85, 30) if rng.random() < 0.6 else zufallsfarbe(rng)
    mischen(bild, farbe, m)


PFEILFARBEN = [(21, 120, 27), (136, 32, 32), (0, 48, 136), (230, 143, 0), (255, 170, 0), (82, 176, 40), (248, 85, 63)]


def pfeil(rng, bild, p0, p1, s):
    m = np.zeros(bild.shape[:2], np.uint8)
    a = int(rng.uniform(90, 215))
    d = np.array(p1, float) - np.array(p0, float)
    n = np.linalg.norm(d) + 1e-6
    d /= n
    q = np.array([-d[1], d[0]])
    breite = s * rng.uniform(0.1, 0.24)
    kopf = s * rng.uniform(0.3, 0.5)
    basis = np.array(p1) - d * kopf
    cv2.line(m, tuple(int(v) for v in p0), tuple(int(v) for v in basis), a, max(1, int(breite)), cv2.LINE_AA)
    pts = np.array([p1, basis + q * kopf * 0.6, basis - q * kopf * 0.6], np.int32)
    cv2.fillConvexPoly(m, pts, a, cv2.LINE_AA)
    farbe = PFEILFARBEN[rng.integers(len(PFEILFARBEN))] if rng.random() < 0.85 else zufallsfarbe(rng)
    mischen(bild, farbe, m)


def koordinaten(rng, bild, y0, x0, s, farbe, ecke=None, text=None):
    if text is None:
        text = "abcdefgh12345678"[rng.integers(16)]
    skala = s * rng.uniform(0.15, 0.24) / 22.0
    dicke = max(1, int(round(s / 60 * rng.uniform(0.8, 1.6))))
    ecke = int(rng.integers(4)) if ecke is None else ecke  # 0 ol, 1 or, 2 ul, 3 ur
    (tw, th), _ = cv2.getTextSize(text, cv2.FONT_HERSHEY_SIMPLEX, skala, dicke)
    r = max(1, int(s * 0.04))
    x = x0 + r if ecke in (0, 2) else x0 + s - tw - r
    y = y0 + th + r if ecke < 2 else y0 + s - r
    cv2.putText(bild, text, (x, y), cv2.FONT_HERSHEY_SIMPLEX, skala, tuple(int(v) for v in farbe), dicke, cv2.LINE_AA)


def cursor(rng, bild, y, x, s):
    pts = np.array([[0, 0], [0, 17], [4, 13], [7, 20], [10, 19], [7, 12], [12, 12]], float) * (s * rng.uniform(0.25, 0.45) / 20)
    pts = (pts + [x, y]).astype(np.int32)
    weiss = rng.random() < 0.6
    cv2.fillPoly(bild, [pts], (255, 255, 255) if weiss else (20, 20, 20), cv2.LINE_AA)
    cv2.polylines(bild, [pts], True, (0, 0, 0) if weiss else (255, 255, 255), max(1, int(s / 60)), cv2.LINE_AA)


# ---------------------------------------------------------------- Figuren
def umfaerben(rng, g, schwarz):
    """Helligkeit der Figur auf zwei neue Farben abbilden (Struktur bleibt erhalten)."""
    rgb, al = g[..., :3], g[..., 3]
    lum = cv2.cvtColor(rgb, cv2.COLOR_RGB2GRAY)
    lum = np.minimum(lum.astype(np.uint16) * 255 // np.maximum(al, 1), 255).astype(np.uint8)
    if schwarz:
        dunkel = np.array(zufallsfarbe(rng, 0, 75), np.float32)
        hell = np.array(zufallsfarbe(rng, 140, 256), np.float32)
    else:
        dunkel = np.array(zufallsfarbe(rng, 0, 80), np.float32)
        h = int(rng.integers(200, 256))
        hell = np.clip(np.array([h, h - rng.integers(0, 30), h - rng.integers(0, 60)], np.float32), 0, 255)
    lut = (dunkel + (hell - dunkel) * np.linspace(0, 1, 256, dtype=np.float32)[:, None]).astype(np.uint8)
    neu = cv2.LUT(cv2.merge([lum, lum, lum]), lut.reshape(256, 1, 3))
    aus = g.copy()
    aus[..., :3] = cv2.multiply(neu, cv2.merge([al, al, al]), scale=1 / 255)
    return aus


def flachstil(rng, g, schwarz):
    """Neuer Stil aus der Silhouette: Füllfarbe, Umriss, optional die Innenlinien."""
    al = g[..., 3]
    s = al.shape[0]
    fuell = np.array(zufallsfarbe(rng, 10, 80) if schwarz else zufallsfarbe(rng, 215, 256), np.uint8)
    rand = zufallsfarbe(rng, 150, 256) if schwarz and rng.random() < 0.25 else zufallsfarbe(rng, 0, 60)
    bild = np.empty((s, s, 3), np.uint8)
    bild[:] = fuell
    if rng.random() < 0.7:  # Innenzeichnung als Kontrastlinien übernehmen
        lum = cv2.cvtColor(g[..., :3], cv2.COLOR_RGB2GRAY)
        kanten = cv2.Canny(lum, 60, 150)
        linie = zufallsfarbe(rng, 140, 230) if schwarz else zufallsfarbe(rng, 0, 80)
        mischen(bild, linie, (cv2.GaussianBlur(kanten, (3, 3), 0) * float(rng.uniform(0.5, 1.0))).astype(np.uint8))
    d = int(round(s * rng.uniform(0.0, 0.045)))
    if d > 0:
        innen = cv2.erode(al, np.ones((2 * d + 1, 2 * d + 1), np.uint8))
        mischen(bild, rand, cv2.subtract(al, innen))
    aus = np.empty_like(g)
    aus[..., :3] = cv2.multiply(bild, cv2.merge([al, al, al]), scale=1 / 255)
    aus[..., 3] = al
    return aus


VERFORMEN = 0  # 0 Grundstufe, 1 Proportionen verändern, 2 starke Form- und Stilstreuung
SAETZE = None  # None = TRAIN_SAETZE (gewichtet), sonst Liste gleich gewichteter Sätze


def verformen(rng, g):
    """Breite höhenabhängig (Kopf/Fuß), Höhe nichtlinear und leichte Wellen: neue Silhouetten."""
    q = g.shape[0]
    t = np.linspace(-1, 1, q, dtype=np.float32)
    x, y = np.meshgrid(t, t)
    breite = 1 + rng.uniform(-0.28, 0.22) * y + rng.uniform(-0.18, 0.18) * np.cos(np.pi * y) - rng.uniform(0, 0.2)
    qx = x / np.maximum(breite, 0.55)
    qy = y + rng.uniform(-0.16, 0.16) * (1 - y * y)
    qx += rng.uniform(-0.04, 0.04) * np.sin(y * rng.uniform(2, 6) + rng.uniform(0, 6))
    qy += rng.uniform(-0.04, 0.04) * np.sin(x * rng.uniform(2, 6) + rng.uniform(0, 6))
    return cv2.remap(g, ((qx + 1) * (q - 1) / 2).astype(np.float32), ((qy + 1) * (q - 1) / 2).astype(np.float32),
                     cv2.INTER_LINEAR, borderMode=cv2.BORDER_CONSTANT)


def staerker(rng, g, schwarz):
    """Stufe 2: Strichstärke, hohl/gefüllt, Farbtöne, Verlauf, ohne Innenlinien."""
    al = g[..., 3]
    q = al.shape[0]
    rgb = g[..., :3]
    kern = lambda a: np.ones((2 * max(1, int(q * a)) + 1,) * 2, np.uint8)
    u = rng.random()
    if u < 0.18:  # dunkle Linien verstärken oder ausdünnen
        rgb = (cv2.erode if rng.random() < 0.6 else cv2.dilate)(rgb, kern(rng.uniform(0.004, 0.012)))
        rgb = np.minimum(rgb, al[..., None])
    u = rng.random()
    if u < 0.30:  # einfarbige Fläche (ohne Innenlinien), optional mit Umriss
        ton = int(rng.integers(215, 256)) if not schwarz else int(rng.integers(15, 105))
        farbe = np.clip(ton + rng.integers(-30, 31, 3), 0, 255).astype(np.uint8)
        bild = np.empty((q, q, 3), np.uint8)
        bild[:] = farbe
        if rng.random() < (0.85 if not schwarz else 0.35):
            rand = al - cv2.erode(al, kern(rng.uniform(0.008, 0.045)))
            mischen(bild, zufallsfarbe(rng, 0, 90) if not schwarz else zufallsfarbe(rng, 0, 200), rand)
        rgb = cv2.multiply(bild, cv2.merge([al, al, al]), scale=1 / 255)
    elif u < 0.36 and not schwarz:  # nur Umriss (wie im Buchdruck), Feld scheint durch
        rand = cv2.subtract(al, cv2.erode(al, kern(rng.uniform(0.018, 0.04))))
        lum = cv2.cvtColor(rgb, cv2.COLOR_RGB2GRAY)
        linien = cv2.multiply(cv2.subtract(al, lum), al, scale=1 / 255)
        al = cv2.max(rand, linien)
        rgb = np.zeros_like(rgb)
    if rng.random() < 0.35:  # Verlauf wie bei 3D-Sätzen
        w = rng.uniform(0, 2 * np.pi)
        t = np.linspace(-1, 1, q, dtype=np.float32)
        rampe = 1 + (np.cos(w) * t[None, :] + np.sin(w) * t[:, None]) * rng.uniform(0.1, 0.38)
        hell = rng.uniform(0, 70) if schwarz else 0.0
        rgb = np.clip(rgb * rampe[..., None] + hell * np.clip(1 - rampe, 0, 1)[..., None] * (al[..., None] / 255), 0, 255).astype(np.uint8)
        rgb = np.minimum(rgb, al[..., None])
    return np.dstack([rgb, al])


def figur_zeichnen(rng, bild, satz, klasse, cy, cx, s, masse, augment=True):
    """Figur der Kantenlänge masse (relativ zur Feldgröße s) mittig auf (cx, cy) zeichnen."""
    ziel = max(8, int(round(s * masse)))
    g = glyphe(satz, klasse, ziel)
    schwarz = klasse > 6
    q = g.shape[0]
    if augment and VERFORMEN == 2:
        masse = rng.uniform(0.70, 1.05)
        ziel = max(8, int(round(s * masse)))
        g = glyphe(satz, klasse, ziel)
        if rng.random() < 0.75:
            g = verformen(rng, g)
        g = staerker(rng, g, schwarz)
        q = g.shape[0]  # Mip-Stufe kann sich durch die neue Größe geändert haben
    elif augment and VERFORMEN:
        if rng.random() < 0.7:
            g = verformen(rng, g)
        if rng.random() < 0.3:
            masse *= rng.uniform(0.78, 0.95)
            ziel = max(8, int(round(s * masse)))
    if augment:
        u = rng.random()
        if u < 0.28:
            g = umfaerben(rng, g, schwarz)
        elif u < 0.40:
            g = flachstil(rng, g, schwarz)
    # Affine: Skalierung je Achse, Scherung, leichte Drehung, Spiegelung
    sx = sy = ziel / q
    scher = winkel = 0.0
    spiegel = 1.0
    if augment:
        stark = 1.8 if VERFORMEN == 2 else 1.0
        sx *= rng.uniform(1 - 0.14 * stark, 1 + 0.1 * stark) if stark > 1 else rng.uniform(0.86, 1.1)
        sy *= rng.uniform(0.9, 1.1)
        scher = rng.uniform(-0.07, 0.07) * stark
        winkel = rng.uniform(-0.06, 0.06) * stark
        if rng.random() < 0.08:
            spiegel = -1.0
    c, sn = np.cos(winkel), np.sin(winkel)
    A = np.array([[c, -sn], [sn, c]]) @ np.array([[sx * spiegel, sx * scher], [0, sy]])
    seite = int(ziel * 1.3) + 4
    ox, oy = cx - seite // 2, cy - seite // 2
    t = np.array([cx - ox, cy - oy]) - A @ np.array([q / 2, q / 2])
    w = cv2.warpAffine(g, np.hstack([A, t[:, None]]), (seite, seite), flags=cv2.INTER_LINEAR)
    al = w[..., 3]
    if augment and rng.random() < 0.18:  # zusätzlicher Umriss
        d = max(1, int(s * rng.uniform(0.008, 0.03)))
        aussen = cv2.dilate(al, np.ones((2 * d + 1, 2 * d + 1), np.uint8))
        rand = (255, 255, 255) if schwarz and rng.random() < 0.6 else (0, 0, 0)
        basis = np.empty(w.shape[:2] + (3,), np.uint8)
        basis[:] = rand
        basis = cv2.multiply(basis, cv2.merge([aussen, aussen, aussen]), scale=1 / 255)
        inv = 255 - al
        w[..., :3] = cv2.add(w[..., :3], cv2.multiply(basis, cv2.merge([inv, inv, inv]), scale=1 / 255))
        al = w[..., 3] = aussen
    # auf das Bild zuschneiden
    H, W = bild.shape[:2]
    x0, y0, x1, y1 = max(ox, 0), max(oy, 0), min(ox + seite, W), min(oy + seite, H)
    if x0 >= x1 or y0 >= y1:
        return
    teil = bild[y0:y1, x0:x1]
    if augment and rng.random() < (0.35 if VERFORMEN == 2 else 0.15):  # Schlagschatten
        d = max(1, int(s * rng.uniform(0.02, 0.07)))
        schatten = cv2.GaussianBlur(al, (0, 0), d * 0.7)
        schatten = np.roll(schatten, (d, d), (0, 1))
        mischen(teil, (0, 0, 0), (schatten[y0 - oy:y1 - oy, x0 - ox:x1 - ox] * float(rng.uniform(0.25, 0.6))).astype(np.uint8))
    w = w[y0 - oy:y1 - oy, x0 - ox:x1 - ox]
    inv = 255 - w[..., 3]
    teil[:] = cv2.add(cv2.multiply(teil, cv2.merge([inv, inv, inv]), scale=1 / 255), w[..., :3])


def bildfehler(rng, bild):
    """Helligkeit, Kontrast, Farbstich, Unschärfe, Rauschen."""
    if rng.random() < 0.6:
        bild = cv2.convertScaleAbs(bild, alpha=float(rng.uniform(0.75, 1.25)), beta=float(rng.uniform(-28, 28)))
    if rng.random() < 0.2:
        lut = (255 * (np.arange(256) / 255.0) ** rng.uniform(0.7, 1.45)).astype(np.uint8)
        bild = cv2.LUT(bild, lut)
    if rng.random() < 0.15:
        hsv = cv2.cvtColor(bild, cv2.COLOR_RGB2HSV)
        hsv[..., 1] = cv2.convertScaleAbs(hsv[..., 1], alpha=float(rng.uniform(0.2, 1.5)))
        bild = cv2.cvtColor(hsv, cv2.COLOR_HSV2RGB)
    if rng.random() < 0.25:
        bild = cv2.GaussianBlur(bild, (0, 0), float(rng.uniform(0.3, 0.012 * bild.shape[0] + 0.4)))
    if rng.random() < 0.15:
        r = np.empty(bild.shape, np.int16)
        cv2.setRNGSeed(int(rng.integers(1 << 30)))
        cv2.randn(r, (0, 0, 0), (float(rng.uniform(2, 8)),) * 3)
        bild = cv2.add(bild, r, dtype=cv2.CV_8U)
    return bild


def jpeg(rng, bild, lo=25, hi=100):
    ok, buf = cv2.imencode(".jpg", cv2.cvtColor(bild, cv2.COLOR_RGB2BGR), [cv2.IMWRITE_JPEG_QUALITY, int(rng.integers(lo, hi + 1))])
    return cv2.cvtColor(cv2.imdecode(buf, cv2.IMREAD_COLOR), cv2.COLOR_BGR2RGB)


def satz_ziehen(rng):
    if SAETZE:
        return SAETZE[rng.integers(len(SAETZE))]
    namen = list(TRAIN_SAETZE)
    p = np.array([TRAIN_SAETZE[n] for n in namen])
    return namen[rng.choice(len(namen), p=p / p.sum())]


def kachel(rng, klasse):
    """Eine 64x64-Kachel der gegebenen Klasse."""
    s = int(round(np.exp(rng.uniform(np.log(24), np.log(180)))))
    rand = s // 4 + 2
    n = s + 2 * rand
    hell, dunkel = thema(rng)
    eigen, fremd = (hell, dunkel) if rng.random() < 0.5 else (dunkel, hell)
    u = rng.random()
    art = 0 if u < 0.55 else 1 if u < 0.7 else 2 if u < 0.88 else 3
    bild = textur(rng, n, n, fremd, art)
    bild[rand:rand + s, rand:rand + s] = textur(rng, s, s, eigen, art)
    if rng.random() < 0.3:  # Nachbarn sind gleichfarbig (diagonal / Brettrand)
        aussen = zufallsfarbe(rng)
        seite = rng.integers(4)
        sl = [(slice(0, rand), slice(None)), (slice(rand + s, n), slice(None)),
              (slice(None), slice(0, rand)), (slice(None), slice(rand + s, n))][seite]
        bild[sl] = aussen
    if rng.random() < 0.3:
        hervorhebung(rng, bild, rand, rand, s)
    mitte = rand + s // 2
    satz = satz_ziehen(rng)
    if rng.random() < (0.18 if klasse == 0 else 0.07):
        zugmarke(rng, bild, mitte, mitte, s, ring=klasse != 0 and rng.random() < 0.9)
    koord_oben = rng.random() < 0.3
    if rng.random() < 0.28:
        koordinaten(rng, bild, rand, rand, s, fremd)
    # Überstand einer Nachbarfigur
    if rng.random() < 0.3:
        dy, dx = [(-1, 0), (1, 0), (0, -1), (0, 1)][rng.integers(4)]
        figur_zeichnen(rng, bild, satz, int(rng.integers(1, 13)), mitte + dy * int(s * rng.uniform(0.92, 1.05)),
                       mitte + dx * int(s * rng.uniform(0.92, 1.05)), s, rng.uniform(0.85, 1.22))
    if klasse:
        u = rng.random()
        masse = rng.uniform(0.82, 1.04) if u < 0.82 else rng.uniform(0.7, 0.82) if u < 0.9 else rng.uniform(1.04, 1.18)
        figur_zeichnen(rng, bild, satz, klasse, mitte + int(s * rng.normal(0, 0.02)), mitte + int(s * rng.normal(0, 0.02)), s, masse)
    if koord_oben and rng.random() < 0.5:
        koordinaten(rng, bild, rand, rand, s, fremd)
    if rng.random() < 0.13:
        w = rng.uniform(0, 2 * np.pi)
        richtung = np.array([np.cos(w), np.sin(w)])
        # Pfeil läuft durch das Feld, beginnt oder endet darin
        punkt = np.array([mitte, mitte]) + rng.uniform(-0.35, 0.35, 2) * s
        u = rng.random()
        p0 = punkt if u < 0.25 else punkt - richtung * 2 * s
        p1 = punkt if u > 0.75 else punkt + richtung * 2 * s
        pfeil(rng, bild, p0, p1, s)
    if rng.random() < 0.04:
        cursor(rng, bild, mitte + int(rng.uniform(-0.3, 0.4) * s), mitte + int(rng.uniform(-0.3, 0.4) * s), s)
    # Ausschnitt mit Versatz/Skalierung bis ±6 % des Feldes (meist kleiner)
    f = 0.06 if rng.random() < 0.3 else 0.03
    x0 = rand + rng.uniform(-f, f) * s
    y0 = rand + rng.uniform(-f, f) * s
    b = s * (1 + rng.uniform(-f, f))
    m = np.float32([[s / b, 0, -x0 * s / b], [0, s / b, -y0 * s / b]])
    bild = cv2.warpAffine(bild, m, (s, s), flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)
    bild = bildfehler(rng, bild)
    if rng.random() < 0.6:
        bild = jpeg(rng, bild)
    interp = cv2.INTER_AREA if s > 64 and rng.random() < 0.5 else cv2.INTER_LINEAR
    return cv2.resize(bild, (64, 64), interpolation=interp)


def block(args):
    global VERFORMEN, SAETZE
    seed, n, *rest = args
    VERFORMEN = int(rest[0]) if rest else 0
    SAETZE = rest[1] if len(rest) > 1 else None
    rng = np.random.default_rng(seed)
    y = np.where(rng.random(n) < 0.2, 0, rng.integers(1, 13, n)).astype(np.uint8)
    x = np.stack([kachel(rng, int(k)) for k in y])
    return x, y


def bauen(name, n, seed, verformen=0, saetze=None, prozesse=2):
    TMP.mkdir(parents=True, exist_ok=True)
    x = np.lib.format.open_memmap(TMP / f"{name}_x.npy", "w+", np.uint8, (n, 64, 64, 3))
    y = np.zeros(n, np.uint8)
    teil = 2000
    auftraege = [(seed + i, min(teil, n - i * teil), verformen, saetze) for i in range((n + teil - 1) // teil)]
    with Pool(prozesse) as p:
        for i, (bx, by) in enumerate(p.imap(block, auftraege)):
            x[i * teil:i * teil + len(by)] = bx
            y[i * teil:i * teil + len(by)] = by
            if i % 20 == 0:
                print(name, i * teil, flush=True)
    x.flush()
    np.save(TMP / f"{name}_y.npy", y)


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "bauen"
    cache_bauen()
    if cmd == "bauen2":
        bauen("train2", int(os.environ.get("N_TRAIN2", 200_000)), 5000, verformen=1)
        print("fertig")
    elif cmd == "bauen3":  # starke Streuung, nur Trainingssätze
        bauen("train3", int(os.environ.get("N_TRAIN3", 220_000)), 11000, verformen=2, prozesse=1)
        print("fertig")
    elif cmd == "bauen_alle":  # ausgeliefertes Modell: Zusatzkacheln der drei Messsätze
        # Anteil 3,5 : 9,5 wie bei Gewichten merida 1,5 / pirouetti 1 / fantasy 1 neben TRAIN_SAETZE
        zusatz = ["merida"] * 3 + ["pirouetti"] * 2 + ["fantasy"] * 2
        bauen("h1", 155_000, 13000, saetze=zusatz, prozesse=1)
        bauen("h2", 74_000, 14000, verformen=1, saetze=zusatz, prozesse=1)
        print("fertig")
    elif cmd == "bauen":
        bauen("val", int(os.environ.get("N_VAL", 16000)), 900_000)
        bauen("train", int(os.environ.get("N_TRAIN", 420_000)), 1)
        bauen("train2", int(os.environ.get("N_TRAIN2", 200_000)), 5000, verformen=1)
        print("fertig")
    elif cmd == "kontakt":
        x, y = block((int(sys.argv[2]) if len(sys.argv) > 2 else 5, 160))
        ordnung = np.argsort(y, kind="stable")
        zeilen = []
        for z in range(10):
            zellen = []
            for i in ordnung[z * 16:(z + 1) * 16]:
                c = cv2.resize(cv2.cvtColor(x[i], cv2.COLOR_RGB2BGR), (96, 96), interpolation=cv2.INTER_NEAREST)
                cv2.putText(c, KLASSEN[y[i]], (2, 94), 0, 0.45, (255, 0, 255), 1)
                zellen.append(cv2.copyMakeBorder(c, 2, 2, 2, 2, cv2.BORDER_CONSTANT))
            zeilen.append(np.hstack(zellen))
        cv2.imwrite(str(TMP / "kontakt_train.png"), np.vstack(zeilen))
