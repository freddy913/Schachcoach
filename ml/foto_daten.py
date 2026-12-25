#!/usr/bin/env python3
"""Fotodaten (ChessReD2K, CC BY-NC-SA 4.0 -> nur privat/nicht kommerziell).

  foto_daten.py entpacken   Fotos halbiert (1512/1536 px) aus der Zip streamen
  foto_daten.py bauen       Feldausschnitte (mit Rand) je Aufteilung cachen

Aufteilung: splits/chessred2k aus annotations.json (nach Partien getrennt).
"""
import io, json, os, sys, zipfile
from multiprocessing import Pool
import numpy as np

FOTO = os.environ.get('FOTO', '/home/claude/foto')
KLEIN = os.path.join(FOTO, 'klein')
ARBEIT = os.path.join(FOTO, 'arbeit')
ZIP = os.path.join(FOTO, 'chessred2k.zip')

# ChessReD-Kategorie -> Klasse der App (leer, P,N,B,R,Q,K, p,n,b,r,q,k)
KAT = {0: 1, 1: 4, 2: 2, 3: 3, 4: 5, 5: 6, 6: 7, 7: 10, 8: 8, 9: 9, 10: 11, 11: 12, 12: 0}
# Geometrie wie Kacheln.erweitert (64x96, Feld unten) plus RAND Pixel ringsum fuer Verschiebungen
B, H, OBEN, RAND, F = 64, 96, 0.5, 6, 64

_zip = None


def _eins(eintrag):
    global _zip
    from PIL import Image
    name, pfad = eintrag
    ziel = os.path.join(KLEIN, name)
    if os.path.exists(ziel):
        return
    if _zip is None:
        _zip = zipfile.ZipFile(ZIP)
    im = Image.open(io.BytesIO(_zip.read(pfad)))
    w, h = im.size
    im.draft('RGB', (w // 2, h // 2))  # JPEG direkt halb dekodieren
    im.convert('RGB').save(ziel + '.tmp', 'JPEG', quality=92)
    os.replace(ziel + '.tmp', ziel)


def lade():
    a = json.load(open(os.path.join(FOTO, 'annotations.json')))
    bilder = {x['id']: x for x in a['images']}
    ecken = {x['image_id']: x['corners'] for x in a['annotations']['corners']}
    split = {k: sorted(v['image_ids']) for k, v in a['splits']['chessred2k'].items()}
    feld = {i: {} for i in ecken}
    for p in a['annotations']['pieces']:
        if p['image_id'] in feld:
            feld[p['image_id']][p['chessboard_position']] = (KAT[p['category_id']], p.get('bbox'))
    return bilder, ecken, split, feld


def entpacken():
    bilder, ecken, split, _ = lade()
    os.makedirs(KLEIN, exist_ok=True)
    liste = [(bilder[i]['file_name'], bilder[i]['path']) for s in split.values() for i in s]
    with Pool(2) as p:
        for n, _ in enumerate(p.imap_unordered(_eins, liste, chunksize=4)):
            if n % 200 == 0:
                print(n, len(liste), flush=True)
    print('fertig', len(os.listdir(KLEIN)))


def ordne(p):
    """Port von ordne() in FotoFinder.kt: oben-links, oben-rechts, unten-rechts, unten-links."""
    p = np.asarray(p, float)
    m = p.mean(0)
    k = p[np.argsort(np.arctan2(p[:, 1] - m[1], p[:, 0] - m[0]), kind='stable')]
    s = min(range(4), key=lambda i: k[i, 1] + k[(i + 1) % 4, 1])
    return np.array([k[(s + i) % 4] for i in range(4)])


def homographie(ecken, groesse=8 * F):
    import cv2
    z = np.float32([[0, 0], [groesse, 0], [groesse, groesse], [0, groesse]])
    return cv2.getPerspectiveTransform(np.float32(ecken), z)


def bretttabelle(feld_eines_bildes, ecken_bild):
    """Bildraster (zeilenweise) -> Schachfeld. ecken_bild: geordnete Ecken (Pixel der kleinen Bilder).

    Die Eckennamen in den Annotationen sind brettbezogen; welche Brettecke welches Feld ist, wird
    aus den Figurenboxen bestimmt (8 moegliche Lagen, Fusspunkt muss im eigenen Feld liegen).
    """
    import cv2
    Hm = homographie(ecken_bild)
    fuss, pos = [], []
    for sq, (kl, box) in feld_eines_bildes.items():
        if kl and box:
            x, y, w, h = box
            fuss.append((x + w / 2, y + h * 0.85))
            pos.append((ord(sq[0]) - 97, 8 - int(sq[1])))
    q = cv2.perspectiveTransform(np.float32(fuss)[None], Hm)[0] / F - 0.5  # (spalte, reihe) im Bild
    pos = np.array(pos, float)
    beste = None
    for spiegel in (False, True):
        for dreh in range(4):
            c = pos - 3.5
            if spiegel:
                c = c * [-1, 1]
            for _ in range(dreh):
                c = np.stack([-c[:, 1], c[:, 0]], 1)
            fehler = np.median(np.hypot(*(c + 3.5 - q).T))
            if beste is None or fehler < beste[0]:
                beste = (fehler, spiegel, dreh)
    fehler, spiegel, dreh = beste
    tab = [None] * 64
    for linie in range(8):
        for r in range(8):  # r = 0 ist Reihe 8
            c = np.array([linie - 3.5, r - 3.5])
            if spiegel:
                c = c * [-1, 1]
            for _ in range(dreh):
                c = np.array([-c[1], c[0]])
            sp, ze = (c + 3.5).round().astype(int)
            tab[ze * 8 + sp] = 'abcdefgh'[linie] + str(8 - r)
    return tab, fehler, spiegel


def ausschnitte(rgb, Hbrett, rand=RAND):
    """64 Ausschnitte (zeilenweise im Bildraster), gleiche Matrix wie Kacheln.erweitert."""
    import cv2
    aus = np.empty((64, H + 2 * rand, B + 2 * rand, 3), np.uint8)
    for i in range(64):
        T = np.array([[1, 0, -(i % 8) * F + rand], [0, 1, -(i // 8 - OBEN) * F + rand], [0, 0, 1]], float)
        aus[i] = cv2.warpPerspective(rgb, T @ Hbrett, (B + 2 * rand, H + 2 * rand))
    return aus


def lies(name):
    import cv2
    return cv2.cvtColor(cv2.imread(os.path.join(KLEIN, name)), cv2.COLOR_BGR2RGB)


def wahrheit(i, bilder, ecken, feld):
    """(geordnete Ecken in kleinen Pixeln, 64 Klassen im Bildraster, Pruefwerte)."""
    from PIL import Image
    b = bilder[i]
    w, _ = Image.open(os.path.join(KLEIN, b['file_name'])).size
    k = w / b['width']
    e = ordne([ecken[i][n] for n in ('top_left', 'top_right', 'bottom_right', 'bottom_left')]) * k
    f = {sq: (kl, [v * k for v in box] if box else None) for sq, (kl, box) in feld[i].items()}
    tab, fehler, spiegel = bretttabelle(f, e)
    kl = np.array([f.get(sq, (0, None))[0] for sq in tab], np.uint8)
    return e, kl, fehler, spiegel


def bauen():
    import cv2
    cv2.setNumThreads(1)
    bilder, ecken, split, feld = lade()
    os.makedirs(ARBEIT, exist_ok=True)
    for name, ids in split.items():
        x = np.lib.format.open_memmap(os.path.join(ARBEIT, f'{name}_x.npy'), 'w+', np.uint8,
                                      (len(ids) * 64, H + 2 * RAND, B + 2 * RAND, 3))
        y = np.empty(len(ids) * 64, np.uint8)
        fehler, spiegel = [], 0
        for n, i in enumerate(ids):
            e, kl, f, sp = wahrheit(i, bilder, ecken, feld)
            fehler.append(f)
            spiegel += sp
            x[n * 64:(n + 1) * 64] = ausschnitte(lies(bilder[i]['file_name']), homographie(e))
            y[n * 64:(n + 1) * 64] = kl
            if n % 200 == 0:
                print(name, n, flush=True)
        x.flush()
        np.save(os.path.join(ARBEIT, f'{name}_y.npy'), y)
        print(name, len(ids), 'Lagefehler max %.2f Felder, gespiegelt %d' % (max(fehler), spiegel),
              np.bincount(y, minlength=13).tolist())


if __name__ == '__main__':
    {'entpacken': entpacken, 'bauen': bauen}[sys.argv[1]]()
