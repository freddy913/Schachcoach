#!/usr/bin/env python3
"""Wandelt die cburnett-SVGs (GPLv2+, Colin M.L. Burnett, aus lichess-org/lila) in VectorDrawables.

Aufruf: python3 -I tools/figuren_erzeugen.py <Ordner mit wP.svg ...>
Die SVGs werden nur als XML gelesen. Unbekannte Elemente oder Attribute brechen ab.
"""
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ZIEL = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/drawable"
ZAHL = re.compile(r"[-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?")
ANZAHL = dict(m=2, l=2, h=1, v=1, c=6, s=4, q=4, t=2, a=7, z=0)
ERBE = ("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "fill-rule")


def pfad(d):
    """Schreibt Pfaddaten in rein absoluten Befehlen mit eindeutigen Leerzeichen.

    Androids nativer Parser für VectorDrawables wertet relative Befehle nach z anders aus als SVG
    (der schwarze Turm wurde dadurch zerrissen). Außerdem liest er kompakte Bogen-Flags nicht.
    Jeder Teilpfad beginnt deshalb mit einem absoluten M.
    """
    aus, i, befehl = [], 0, None
    x = y = start_x = start_y = 0.0
    offen = False
    while i < len(d):
        c = d[i]
        if c in " ,\t\n":
            i += 1
            continue
        if c.isalpha():
            befehl = c
            i += 1
            if c.lower() == "z":
                aus.append("Z")
                x, y, offen, befehl = start_x, start_y, False, None
            continue
        assert befehl, d
        art, rel = befehl.upper(), befehl.islower()
        werte = []
        for k in range(ANZAHL[befehl.lower()]):
            while d[i] in " ,\t\n":
                i += 1
            if art == "A" and k in (3, 4):
                werte.append(int(d[i]))
                i += 1
            else:
                m = ZAHL.match(d, i)
                werte.append(float(m.group()))
                i = m.end()
        if rel:
            if art == "H":
                werte[0] += x
            elif art == "V":
                werte[0] += y
            elif art == "A":
                werte[5] += x
                werte[6] += y
            else:
                werte = [w + (x if k % 2 == 0 else y) for k, w in enumerate(werte)]
        if art != "M" and not offen:
            aus.append(f"M {zahl(x)} {zahl(y)}")
        aus.append(art + " " + " ".join(zahl(w) for w in werte))
        offen = True
        if art == "H":
            x = werte[0]
        elif art == "V":
            y = werte[0]
        else:
            x, y = werte[-2], werte[-1]
        if art == "M":
            start_x, start_y = x, y
            # Weitere Koordinatenpaare nach M sind Linien.
            befehl = "l" if rel else "L"
    return " ".join(aus)


def zahl(w):
    """Kürzeste Schreibweise mit höchstens vier Nachkommastellen."""
    return f"{w:.4f}".rstrip("0").rstrip(".") if round(w, 4) != 0 else "0"


def farbe(f):
    if f is None or f == "none":
        return None
    assert re.fullmatch(r"#[0-9a-fA-F]{3}([0-9a-fA-F]{3})?", f), f
    if len(f) == 4:
        f = "#" + "".join(2 * c for c in f[1:])
    return f.upper()


def laufe(el, stil, pfade):
    stil = {**stil, **{k: v for k, v in el.attrib.items() if k in ERBE}}
    tag = el.tag.split("}")[1]
    unbekannt = set(el.attrib) - set(ERBE) - {"d", "cx", "cy", "r", "width", "height", "viewBox", "style"}
    assert not unbekannt, unbekannt
    if tag in ("svg", "g"):
        for kind in el:
            laufe(kind, stil, pfade)
        return
    if tag == "path":
        d = pfad(el.attrib["d"])
    elif tag == "circle":
        cx, cy, r = (float(el.attrib[k]) for k in ("cx", "cy", "r"))
        d = pfad(f"M {cx - r} {cy} a {r} {r} 0 1 0 {2 * r} 0 a {r} {r} 0 1 0 {-2 * r} 0 z")
    else:
        raise AssertionError(tag)
    a = [f'android:pathData="{d}"']
    fuell = farbe(stil.get("fill", "#000000"))
    if fuell:
        a.append(f'android:fillColor="{fuell}"')
        if stil.get("fill-rule") == "evenodd":
            a.append('android:fillType="evenOdd"')
    strich = farbe(stil.get("stroke"))
    if strich:
        a += [f'android:strokeColor="{strich}"',
              f'android:strokeWidth="{stil.get("stroke-width", "1")}"',
              f'android:strokeLineCap="{stil.get("stroke-linecap", "butt")}"',
              f'android:strokeLineJoin="{stil.get("stroke-linejoin", "miter")}"']
    pfade.append("    <path\n        " + "\n        ".join(a) + " />")


def main(quelle):
    ZIEL.mkdir(parents=True, exist_ok=True)
    for c in "wb":
        for p in "kqrbnp":
            wurzel = ET.parse(pathlib.Path(quelle) / f"{c}{p.upper()}.svg").getroot()
            pfade = []
            laufe(wurzel, {}, pfade)
            (ZIEL / f"figur_{c}{p}.xml").write_text(
                '<?xml version="1.0" encoding="utf-8"?>\n'
                "<!-- cburnett von Colin M.L. Burnett, GPLv2+; erzeugt von tools/figuren_erzeugen.py -->\n"
                '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
                '    android:width="45dp" android:height="45dp"\n'
                '    android:viewportWidth="45" android:viewportHeight="45">\n'
                + "\n".join(pfade) + "\n</vector>\n", encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv[1])
