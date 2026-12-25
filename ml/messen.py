"""Messung mit der TFLite-Datei auf ganzen, erzeugten Brettbildern.

Aufruf: python3 messen.py [--bretter 100] [--versatz 0.03] [--saat 7]
--bretter = Bretter je Figurensatz (9 bekannte, 3 zurückgehaltene Sätze).
Ein Brettbild entsteht wie ein Screenshot (24..180 px je Feld), wird als JPEG
gespeichert, an leicht ungenauen Ecken auf 512x512 entzerrt und in 64 Kacheln zerlegt.
"""
import argparse
import hashlib
import time
from pathlib import Path

import chess
import cv2
import numpy as np
from ai_edge_litert.interpreter import Interpreter

import daten as d

MODELL = Path(__file__).parent / "modell" / "figuren_screenshot.tflite"


def stellungen(rng, n):
    """Stellungen aus zufällig gespielten, aber plausiblen Partien (Schlagzüge/Rochade bevorzugt)."""
    aus = []
    while len(aus) < n:
        b = chess.Board()
        ende = int(rng.integers(0, 110))
        for _ in range(ende):
            zuege = list(b.legal_moves)
            if not zuege:
                break
            g = np.array([4.0 if b.is_capture(z) else 6.0 if b.is_castling(z) else
                          2.0 if b.piece_type_at(z.from_square) in (chess.PAWN, chess.KNIGHT, chess.BISHOP) else 1.0
                          for z in zuege])
            b.push(zuege[rng.choice(len(zuege), p=g / g.sum())])
        aus.append(b.copy())
    return aus


def brettbild(rng, brett, satz, versatz):
    """Liefert (64 Kacheln, 64 Klassen, Bildausschnitt für Kontaktbogen)."""
    s = int(round(np.exp(rng.uniform(np.log(24), np.log(180)))))
    n, rand = 8 * s, max(8, s // 2)
    hell, dunkel = d.thema(rng)
    u = rng.random()
    art = 0 if u < 0.6 else 1 if u < 0.7 else 2 if u < 0.9 else 3
    bild = np.empty((n + 2 * rand,) * 2 + (3,), np.uint8)
    bild[:] = d.zufallsfarbe(rng)  # App-Hintergrund um das Brett
    h_tex, d_tex = d.textur(rng, n, n, hell, art), d.textur(rng, n, n, dunkel, art)
    yy, xx = np.mgrid[0:n, 0:n]
    feld = ((yy // s + xx // s) % 2).astype(bool)
    bild[rand:rand + n, rand:rand + n] = np.where(feld[..., None], d_tex, h_tex)

    gedreht = rng.random() < 0.5
    raster = np.zeros(64, np.int64)  # Index 0 = oben links im Bild
    for sq, p in brett.piece_map().items():
        r, f = 7 - chess.square_rank(sq), chess.square_file(sq)
        if gedreht:
            r, f = 7 - r, 7 - f
        raster[r * 8 + f] = p.piece_type + (0 if p.color else 6)

    ecke = lambda i: (rand + (i % 8) * s, rand + (i // 8) * s)  # (x, y)
    mitte = lambda i: (ecke(i)[0] + s // 2, ecke(i)[1] + s // 2)
    if rng.random() < 0.6:  # letzter Zug
        farbe = d.HERVOR[rng.integers(len(d.HERVOR))]
        alpha = float(rng.uniform(0.3, 0.65))
        for i in rng.choice(64, 2, replace=False):
            x, y = ecke(i)
            d.flaeche(bild, y, y + s, x, x + s, farbe, alpha)
    if brett.is_check():
        sq = brett.king(brett.turn)
        r, f = 7 - chess.square_rank(sq), chess.square_file(sq)
        if gedreht:
            r, f = 7 - r, 7 - f
        x, y = ecke(r * 8 + f)
        gy, gx = np.ogrid[-1:1:s * 1j, -1:1:s * 1j]
        d.mischen(bild[y:y + s, x:x + s], (255, 0, 0), (np.clip(1.25 - np.sqrt(gx * gx + gy * gy), 0, 1) * 255).astype(np.uint8))
    if rng.random() < 0.2:  # ausgewählte Figur mit legalen Zügen
        ziele = rng.choice(64, int(rng.integers(2, 9)), replace=False)
        for i in ziele:
            cx, cy = mitte(i)
            d.zugmarke(rng, bild, cy, cx, s, ring=raster[i] != 0)
    if rng.random() < 0.6:  # Koordinaten innen
        schrift = lambda i: hell if (i // 8 + i % 8) % 2 else dunkel
        ecke_reihe, ecke_linie = (0, 3) if rng.random() < 0.6 else (2, 3)
        for k in range(8):
            i = k * 8 if ecke_reihe == 0 else k * 8 + 7
            x, y = ecke(i)
            d.koordinaten(rng, bild, y, x, s, schrift(i), ecke_reihe if ecke_reihe == 0 else 1,
                          str(k + 1 if gedreht else 8 - k))
            x, y = ecke(56 + k)
            d.koordinaten(rng, bild, y, x, s, schrift(56 + k), ecke_linie, ("hgfedcba" if gedreht else "abcdefgh")[k])
    masse = float(rng.uniform(0.85, 1.0))
    for i in np.flatnonzero(raster):
        cx, cy = mitte(i)
        d.figur_zeichnen(rng, bild, satz, int(raster[i]), cy, cx, s, masse, augment=False)
    if rng.random() < 0.25:
        for _ in range(int(rng.integers(1, 4))):
            a, b = rng.choice(64, 2, replace=False)
            d.pfeil(rng, bild, mitte(a), mitte(b), s)
    if rng.random() < 0.1:
        d.cursor(rng, bild, rand + int(rng.integers(n - s // 2)), rand + int(rng.integers(n - s // 2)), s)

    if rng.random() < 0.3:
        bild = cv2.convertScaleAbs(bild, alpha=float(rng.uniform(0.85, 1.15)), beta=float(rng.uniform(-15, 15)))
    if rng.random() < 0.2:
        bild = cv2.GaussianBlur(bild, (0, 0), float(rng.uniform(0.3, 0.01 * s + 0.4)))
    if rng.random() < 0.75:
        bild = d.jpeg(rng, bild)
    # Ecken des Brettfinders: Verschiebung je Ecke bis +-versatz (Anteil einer Feldgröße)
    quelle = np.float32([[rand, rand], [rand + n, rand], [rand + n, rand + n], [rand, rand + n]])
    quelle += rng.uniform(-versatz, versatz, (4, 2)).astype(np.float32) * s
    ziel = np.float32([[0, 0], [512, 0], [512, 512], [0, 512]])
    warp = cv2.warpPerspective(bild, cv2.getPerspectiveTransform(quelle, ziel), (512, 512), flags=cv2.INTER_LINEAR,
                               borderMode=cv2.BORDER_REPLICATE)
    kacheln = warp.reshape(8, 64, 8, 64, 3).swapaxes(1, 2).reshape(64, 64, 64, 3)
    return kacheln, raster, warp


class Netz:
    def __init__(self, pfad, threads=2):
        self.it = Interpreter(model_path=str(pfad), num_threads=threads)
        self.ein = self.it.get_input_details()[0]["index"]
        self.it.resize_tensor_input(self.ein, [64, 64, 64, 3])
        self.it.allocate_tensors()
        self.aus = self.it.get_output_details()[0]["index"]

    def __call__(self, kacheln):
        self.it.set_tensor(self.ein, kacheln.astype(np.float32) / 255)
        self.it.invoke()
        return self.it.get_tensor(self.aus)


def messe(netz, saetze, n, versatz, saat, bogen=None):
    erg = {}
    for k, satz in enumerate(saetze):
        rng = np.random.default_rng((saat, k, d.ALLE.index(satz)))
        P, Y, bilder = [], [], []
        for brett in stellungen(rng, n):
            x, y, warp = brettbild(rng, brett, satz, versatz)
            p = netz(x)
            P.append(p)
            Y.append(y)
            falsch = np.flatnonzero(p.argmax(1) != y)
            if len(bilder) < 2 or (len(falsch) and len(bilder) < 4):
                w = cv2.cvtColor(warp, cv2.COLOR_RGB2BGR)
                for i in falsch:
                    cv2.rectangle(w, (i % 8 * 64, i // 8 * 64), (i % 8 * 64 + 63, i // 8 * 64 + 63), (255, 0, 255), 3)
                    cv2.putText(w, d.KLASSEN[p[i].argmax()], (i % 8 * 64 + 4, i // 8 * 64 + 22), 0, 0.7, (255, 0, 255), 2)
                bilder.append(w)
        erg[satz] = (np.stack(P), np.stack(Y))
        if bogen is not None:
            bogen.append(np.hstack((bilder + [np.zeros((512, 512, 3), np.uint8)] * 4)[:4]))
    return erg


def quoten(P, Y):
    ok = P.argmax(2) == Y
    return ok.mean(), ok.all(1).mean(), ok[Y > 0].mean(), len(Y)


def schwelle_fuer(conf, ok, anteil=0.95):
    """Kleinste Schwelle t, so dass mindestens `anteil` der falschen Felder conf < t haben."""
    f = np.sort(conf[~ok])
    if not len(f):
        return 0.0
    return float(np.nextafter(f[int(np.ceil(anteil * len(f))) - 1], 2.0))


def bericht(name, erg):
    P = np.concatenate([e[0] for e in erg.values()])
    Y = np.concatenate([e[1] for e in erg.values()])
    print(f"\n#### {name}")
    print("| Satz | Bretter | Felder richtig | davon besetzte Felder | ganze Bretter richtig |\n|---|---|---|---|---|")
    for satz, (p, y) in list(erg.items()) + [("**gesamt**", (P, Y))]:
        f, b, bes, n = quoten(p, y)
        print(f"| {satz} | {n} | {100 * f:.2f} % | {100 * bes:.2f} % | {100 * b:.1f} % |")
    conf, pred = P.max(2).ravel(), P.argmax(2).ravel()
    y = Y.ravel()
    return conf, pred, y


def kalibrierung(name, conf, pred, y):
    ok = pred == y
    kanten = [0, 0.5, 0.7, 0.8, 0.9, 0.95, 0.99, 0.999, 1.01]
    print(f"\nKalibrierung {name}: {int((~ok).sum())} von {len(ok)} Feldern falsch")
    print("| Konfidenz | Felder | mittlere Konfidenz | Trefferquote |\n|---|---|---|---|")
    ece = 0
    for lo, hi in zip(kanten, kanten[1:]):
        m = (conf >= lo) & (conf < hi)
        if m.any():
            ece += m.mean() * abs(conf[m].mean() - ok[m].mean())
            print(f"| {lo}–{min(hi, 1)} | {m.sum()} | {conf[m].mean():.3f} | {ok[m].mean():.3f} |")
    print(f"ECE {ece:.4f}")
    print("| Schwelle | falsche markiert | richtige fälschlich markiert | markierte Felder je Brett |\n|---|---|---|---|")
    for t in [0.5, 0.8, 0.9, 0.95, 0.98, 0.99, schwelle_fuer(conf, ok)]:
        m = conf < t
        print(f"| {t:.4f} | {100 * m[~ok].mean() if (~ok).any() else 100:.1f} % | {100 * m[ok].mean():.2f} % | {64 * m.mean():.2f} |")


def verwechslung(conf, pred, y):
    M = np.zeros((13, 13), int)
    np.add.at(M, (y, pred), 1)
    namen = d.KLASSEN
    print("\nVerwechslungsmatrix (Zeile = wahr, Spalte = erkannt)")
    print("      " + "".join(f"{n:>7}" for n in namen))
    for i, z in enumerate(M):
        print(f"{namen[i]:>5} " + "".join(f"{v:>7}" for v in z))


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--bretter", type=int, default=120)
    p.add_argument("--versatz", type=float, default=0.03)
    p.add_argument("--saat", type=int, default=7)
    p.add_argument("--modell", default=str(MODELL))
    p.add_argument("--alle", action="store_true", help="Modell wurde mit allen 12 Sätzen trainiert")
    a = p.parse_args()
    cv2.setRNGSeed(a.saat)
    d.cache_bauen()
    netz = Netz(a.modell)
    print("Modell", a.modell, Path(a.modell).stat().st_size, "Byte", hashlib.sha256(Path(a.modell).read_bytes()).hexdigest())
    print(f"Ecken-Versatz bis ±{100 * a.versatz:.0f} % eines Feldes, Saat {a.saat}")
    bogen = []
    if a.alle:
        erg = messe(netz, d.ALLE, a.bretter, a.versatz, a.saat, bogen)
        bericht("davon die 9 Sätze des Modells ohne Holdout", {n: erg[n] for n in d.TRAIN_SAETZE})
        gruppen = [("alle 12 Sätze", bericht("Alle 12 Sätze (alle im Training)", erg))]
    else:
        bekannt = bericht("Bekannte Figurensätze", messe(netz, list(d.TRAIN_SAETZE), a.bretter, a.versatz, a.saat, bogen))
        fremd = bericht("Zurückgehaltene Figurensätze", messe(netz, d.HOLDOUT, a.bretter, a.versatz, a.saat, bogen))
        gruppen = [("bekannt", bekannt), ("zurückgehalten", fremd),
                   ("zusammen", [np.concatenate([u, v]) for u, v in zip(bekannt, fremd)])]
    cv2.imwrite(str(d.TMP / "kontakt_messung.png"), cv2.resize(np.vstack(bogen), None, fx=0.5, fy=0.5, interpolation=cv2.INTER_AREA))
    for name, werte in gruppen:
        kalibrierung(name, *werte)
    for name, werte in gruppen[:2]:
        print(f"\n[{name}]", end="")
        verwechslung(*werte)
    for threads in (1, 4):
        n = Netz(a.modell, threads)
        x = np.zeros((64, 64, 64, 3), np.uint8)
        n(x)
        t = time.time()
        for _ in range(20):
            n(x)
        print(f"Inferenz 64 Felder, {threads} Thread(s), dieser Rechner: {(time.time() - t) / 20 * 1000:.1f} ms")


if __name__ == "__main__":
    main()
