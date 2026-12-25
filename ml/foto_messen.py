#!/usr/bin/env python3
"""Messungen am Fotopfad.

  foto_messen.py liste  <teil>            Dateinamen der Aufteilung
  foto_messen.py finder <teil>            Fundquote und Eckenfehler aus finder_<teil>.csv
  foto_messen.py modell <teil> <tflite>   Feld-/Brettquote mit wahren Ecken und ganzer Kette
"""
import os, sys
import numpy as np
import foto_daten as fd


def finder_csv(teil):
    aus = {}
    for z in open(os.path.join(fd.ARBEIT, f'finder_{teil}.csv')):
        t = z.strip().split(';')
        aus[t[0]] = None if t[2] == '-' else (float(t[2]), t[3], np.array(t[4:12], float).reshape(4, 2), int(t[1]))
    return aus


def zuordnung(gefunden, wahr):
    """Beste zyklische Zuordnung: (Drehung k, groesster Eckenfehler in % der Feldbreite)."""
    feld = np.mean([np.linalg.norm(wahr[i] - wahr[(i + 1) % 4]) for i in range(4)]) / 8
    f = [np.linalg.norm(gefunden - np.roll(wahr, -k, 0), axis=1).max() / feld * 100 for k in range(4)]
    k = int(np.argmin(f))
    return k, f[k]


def blick(ecken, klassen_bild, tab):
    """(Neigung, Richtung). Neigung: Hoehenwinkel aus der Stauchung in Brettmitte.
    Richtung: aus Sicht Weiss/Schwarz (Spieler), von der Seite oder schraeg."""
    import cv2
    inv = np.linalg.inv(fd.homographie(ecken))
    c = 4 * fd.F
    p = cv2.perspectiveTransform(np.float32([[[c, c], [c + 1, c], [c, c + 1]]]), inv)[0]
    s = np.linalg.svd(np.stack([p[1] - p[0], p[2] - p[0]], 1), compute_uv=False)
    winkel = np.degrees(np.arcsin(min(1.0, s[1] / s[0])))
    neig = 'flach(<35)' if winkel < 35 else 'mittel(35-55)' if winkel < 55 else 'steil(>55)'
    # Richtung Reihe1 -> Reihe8 im Bild
    pos = {sq: (i % 8 + 0.5, i // 8 + 0.5) for i, sq in enumerate(tab)}
    a = np.float32([[np.array(pos['d1']) * fd.F, np.array(pos['d8']) * fd.F]])
    q = cv2.perspectiveTransform(a, inv)[0]
    d = q[1] - q[0]
    w = np.degrees(np.arctan2(d[0], -d[1]))  # 0 = Reihe 8 oben (Sicht Weiss)
    r = 'Sicht Weiss' if abs(w) <= 25 else 'Sicht Schwarz' if abs(w) >= 155 else \
        'seitlich' if 65 <= abs(w) <= 115 else 'schraeg'
    return neig, r, winkel


def finder(teil):
    bilder, ecken, split, feld = fd.lade()
    erg = finder_csv(teil)
    fehler, ms, gruppen = [], [], {}
    for i in split[teil]:
        name = bilder[i]['file_name']
        if name not in erg:
            continue
        e, kl, _, _ = fd.wahrheit(i, bilder, ecken, feld)
        r = erg[name]
        f = None if r is None else zuordnung(r[2], e)[1]
        fehler.append(f)
        if r:
            ms.append(r[3])
        gruppen.setdefault(bilder[i]['camera'], []).append(f)
    n = len(fehler)
    gef = [f for f in fehler if f is not None]
    print(f'{teil}: {n} Bilder, Fund {len(gef)} ({100*len(gef)/n:.1f}%)')
    for t in (5, 10, 20, 50):
        print(f'  Eckenfehler < {t}% Feld: {sum(f < t for f in gef)} ({100*sum(f < t for f in gef)/n:.1f}%)')
    if gef:
        print('  Fehler Median %.1f%% P75 %.1f%% P90 %.1f%%; %.0f ms/Bild' % (*np.percentile(gef, [50, 75, 90]), np.median(ms)))
    for k, v in gruppen.items():
        print(f'  {k}: {len(v)} Bilder, <20%: {sum(f is not None and f < 20 for f in v)}')


class Modell:
    def __init__(self, pfad):
        from ai_edge_litert.interpreter import Interpreter
        self.it = Interpreter(model_path=pfad, num_threads=int(os.environ.get('THREADS', '1')))
        self.ein = self.it.get_input_details()[0]['index']
        self.it.resize_tensor_input(self.ein, [64, fd.H, fd.B, 3])
        self.it.allocate_tensors()

    def __call__(self, felder):
        """64 Ausschnitte uint8 -> (Softmax [64,13], Merkmale [64,128])."""
        self.it.set_tensor(self.ein, felder.astype(np.float32) / 255)
        self.it.invoke()
        return tuple(self.it.get_tensor(d['index']).copy() for d in self.it.get_output_details())


KUERZEL = ['leer', 'P', 'N', 'B', 'R', 'Q', 'K', 'p', 'n', 'b', 'r', 'q', 'k']


def quoten(titel, fehler, n_figur=None):
    f = np.asarray(fehler)
    print(f'{titel}: {len(f)} Bilder, Felder {100*(1-f.sum()/(64*len(f))):.2f}%, '
          f'Bretter 0 Fehler {100*np.mean(f == 0):.1f}% ({(f == 0).sum()}), '
          f'<=1 Fehler {100*np.mean(f <= 1):.1f}% ({(f <= 1).sum()}), Fehler je Brett {f.mean():.2f}')


def schwellen(titel, p, y):
    """p [N,13], y [N] ueber ganze Bretter."""
    konf, falsch = p.max(1), p.argmax(1) != y
    n = len(y) / 64
    print(f'{titel}: Schwellen (Fehler gesamt {falsch.sum()})')
    for t in (0.6, 0.8, 0.9, 0.95, 0.98, 0.99, 0.995, 0.999):
        u = konf < t
        rest = ((u & falsch).reshape(-1, 64).sum(1), falsch.reshape(-1, 64).sum(1))
        print(f'  <{t}: Fehler markiert {100*(u & falsch).sum()/max(1, falsch.sum()):.1f}%, richtige mitmarkiert '
              f'{100*(u & ~falsch).sum()/(~falsch).sum():.2f}%, markiert je Brett {u.sum()/n:.2f}, '
              f'Bretter ohne unmarkierten Fehler {100*np.mean(rest[0] == rest[1]):.1f}%')


def modell(teil, pfad, nur_wahr):
    bilder, ecken, split, feld = fd.lade()
    ids = split[teil]
    m = Modell(pfad)
    x = np.load(os.path.join(fd.ARBEIT, f'{teil}_x.npy'), mmap_mode='r')
    y = np.load(os.path.join(fd.ARBEIT, f'{teil}_y.npy'))
    r = fd.RAND
    P = np.concatenate([m(np.ascontiguousarray(x[n * 64:(n + 1) * 64, r:r + fd.H, r:r + fd.B]))[0]
                        for n in range(len(ids))])
    falsch = P.argmax(1) != y
    fehler = falsch.reshape(-1, 64).sum(1)
    print(f'=== {teil}, (a) wahre Ecken ===')
    quoten('gesamt', fehler)
    print(f'  besetzte Felder {100*(1-falsch[y != 0].mean()):.2f}% von {(y != 0).sum()}, '
          f'leere {100*(1-falsch[y == 0].mean()):.2f}% von {(y == 0).sum()}')
    print('  je Klasse: ' + ' '.join(f'{KUERZEL[c]} {100*(1-falsch[y == c].mean()):.1f}' for c in range(13)))
    mat = np.zeros((13, 13), int)
    np.add.at(mat, (y, P.argmax(1)), 1)
    np.fill_diagonal(mat, 0)
    top = sorted(((mat[a, b], a, b) for a in range(13) for b in range(13) if mat[a, b]), reverse=True)[:10]
    print('  Verwechslungen (wahr>erkannt): ' + ', '.join(f'{KUERZEL[a]}>{KUERZEL[b]} {v}' for v, a, b in top))
    gruppen = {}
    for n, i in enumerate(ids):
        e, _, _, _ = fd.wahrheit(i, bilder, ecken, feld)
        tab = fd.bretttabelle(feld[i] and {sq: (k, None if not bx else [v * _skala(i, bilder) for v in bx])
                                           for sq, (k, bx) in feld[i].items()}, e)[0]
        neig, richt, _ = blick(e, y[n * 64:(n + 1) * 64], tab)
        for g in (neig, richt, bilder[i]['camera']):
            gruppen.setdefault(g, []).append(n)
    for g, v in sorted(gruppen.items()):
        quoten('  ' + g, fehler[v])
    schwellen('  wahre Ecken', P, y)
    np.save(os.path.join(fd.ARBEIT, f'{teil}_wahr_p.npy'), P)
    if nur_wahr:
        return

    # (b) ganze Kette
    erg = finder_csv(teil)
    kette, liste, roh, markiert, pk, yk = [], [], [], [], [], []
    for n, i in enumerate(ids):
        name = bilder[i]['file_name']
        if erg.get(name) is None:
            kette.append(64)
            continue
        gef = erg[name][2]
        p = m(fd.ausschnitte(fd.lies(name), fd.homographie(gef), rand=0))[0]
        e, kl, _, _ = fd.wahrheit(i, bilder, ecken, feld)
        k = zuordnung(gef, e)[0]  # gefundene Ecke j entspricht wahrer Ecke j+k
        soll = np.rot90(kl.reshape(8, 8), k).ravel()
        kette.append(int((p.argmax(1) != soll).sum()))
        pk.append(p)
        yk.append(soll)
        roh.append(p)
        liste.append((name, gef, n))
    print(f'=== {teil}, (b) Brettfinder + Modell (Brettlage an den wahren Ecken ausgerichtet) ===')
    quoten('gesamt', kette)
    for g, v in sorted(gruppen.items()):
        quoten('  ' + g, np.asarray(kette)[v])
    schwellen('  Kette', np.concatenate(pk), np.concatenate(yk))
    # Eingaben fuer FotoKette.kt (Ausrichtung durch die echte Kotlin-Logik)
    with open(os.path.join(fd.ARBEIT, f'kette_{teil}.txt'), 'w') as f:
        for name, gef, n in liste:
            f.write(name + ';' + ';'.join(f'{v}' for v in gef.ravel()) + '\n')
    np.concatenate(roh).astype('>f4').tofile(os.path.join(fd.ARBEIT, f'kette_{teil}.f32'))


def _skala(i, bilder):
    from PIL import Image
    return Image.open(os.path.join(fd.KLEIN, bilder[i]['file_name'])).size[0] / bilder[i]['width']


def verfremde(a, art):
    """Kuenstlich "anderes Brett": gleiche Wirkung auf alle Fotos. a: uint8 [64,96,64,3]."""
    import cv2
    if art == 'original':
        return a
    if art == 'gestaucht':  # andere Proportionen: Figuren niedriger und schmaler (um den Feldfuss)
        T = np.float32([[0.85, 0, 32 * 0.15], [0, 0.75, 88 * 0.25]])
        return np.stack([cv2.warpAffine(c, T, (fd.B, fd.H), borderMode=cv2.BORDER_REPLICATE) for c in a])
    x = a.astype(np.float32) / 255
    if art == 'kanaele':  # RGB -> BGR: braunes Brett wird blaeulich
        x = x[..., ::-1]
    elif art == 'gruen':
        x = x @ np.float32([[0.45, 0.15, 0.1], [0.3, 0.9, 0.3], [0.1, 0.1, 0.5]]).T
    elif art == 'kontrastarm':
        x = 0.5 + (x - 0.5) * 0.45
    elif art == 'dunkel':
        x = x ** 2.3
    return (np.clip(x, 0, 1) * 255).astype(np.uint8)


ARTEN = ['original', 'kanaele', 'gruen', 'kontrastarm', 'dunkel', 'gestaucht']


def normiert(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


def einlernen(pfad, schritt=4):
    """Je Partie: Prototypen aus den Fotos der Zuege 0 und 1 (Grundstellung bzw. ein Zug danach, mit
    wahren Feldern), Abfrage auf jedem [schritt]-ten weiteren Foto derselben Partie."""
    bilder, _, split, _ = fd.lade()
    m = Modell(pfad)
    r = fd.RAND
    werte = [(a, t) for a in (0.0, 0.3, 0.5, 0.7, 1.0) for t in (0.05, 0.1, 0.2) if a > 0 or t == 0.1]
    for teil in ('val', 'test'):
        x = np.load(os.path.join(fd.ARBEIT, f'{teil}_x.npy'), mmap_mode='r')
        y = np.load(os.path.join(fd.ARBEIT, f'{teil}_y.npy'))
        partien = {}
        for n, i in enumerate(split[teil]):
            partien.setdefault(bilder[i]['game_id'], []).append((bilder[i]['move_id'], n))
        print(f'=== Einlernen, {teil} ===')
        for art in ARTEN:
            fehler = {w: [] for w in werte}
            for l in partien.values():
                l.sort()

                def lauf(n):
                    p, f = m(verfremde(np.ascontiguousarray(x[n * 64:(n + 1) * 64, r:r + fd.H, r:r + fd.B]), art))
                    return p, normiert(f)
                stuetz = [lauf(n) for _, n in l[:2]]
                sf = np.concatenate([f for _, f in stuetz])
                sy = np.concatenate([y[n * 64:(n + 1) * 64] for _, n in l[:2]])
                proto = normiert(np.stack([sf[sy == c].sum(0) for c in range(13)]))
                for _, n in l[2::schritt]:
                    p, f = lauf(n)
                    cos = f @ proto.T
                    soll = y[n * 64:(n + 1) * 64]
                    for a, t in werte:
                        e = np.exp((cos - cos.max(1, keepdims=True)) / t)
                        q = (1 - a) * p + a * e / e.sum(1, keepdims=True)
                        fehler[a, t].append(int((q.argmax(1) != soll).sum()))
            print(f'{art:12s} ({len(fehler[werte[0]])} Abfragefotos): ' + ' '.join(
                f'a={a}/t={t}: {100*(1-np.mean(v)/64):.2f}/{100*np.mean(np.array(v) == 0):.0f}'
                for (a, t), v in fehler.items()), flush=True)


def ende(teil):
    """Vergleicht die Ausgabe von FotoKette.kt (Stellung in FEN-Reihenfolge) mit der Wahrheit."""
    bilder, ecken, split, feld = fd.lade()
    aus = {z.split(';')[0]: z.strip().split(';')[1:] for z in open(os.path.join(fd.ARBEIT, f'kette_{teil}.out'))}
    fehler, lage = [], 0
    for i in split[teil]:
        name = bilder[i]['file_name']
        if name not in aus:
            fehler.append(64)
            continue
        soll = np.array([feld[i].get('abcdefgh'[k % 8] + str(8 - k // 8), (0, None))[0] for k in range(64)])
        ist = np.array(aus[name][1].split(','), int)
        f = [(np.rot90(ist.reshape(8, 8), d).ravel() != soll).sum() for d in range(4)]
        fehler.append(int(f[0]))
        lage += int(np.argmin(f) == 0)
    print(f'=== {teil}, (c) Ende zu Ende inkl. Ausrichtung (FEN wie in der App) ===')
    quoten('gesamt', fehler)
    print(f'  Ausrichtung richtig: {lage} von {len(aus)} ({100*lage/len(aus):.1f}%)')


if __name__ == '__main__':
    befehl, teil = sys.argv[1], sys.argv[2]
    if befehl == 'einlernen':
        einlernen(teil)
        sys.exit()
    if befehl == 'liste':
        bilder, _, split, _ = fd.lade()
        ids = split[teil]
        schritt = int(os.environ.get('SCHRITT', '1'))
        print('\n'.join(bilder[i]['file_name'] for i in ids[::schritt]))
    elif befehl == 'finder':
        finder(teil)
    elif befehl == 'modell':
        modell(teil, sys.argv[3], '--nur-wahr' in sys.argv)
    elif befehl == 'ende':
        ende(teil)
