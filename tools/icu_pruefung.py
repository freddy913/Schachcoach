#!/usr/bin/env python3
"""Uebersetzt alle Regex-Literale der Kotlin-Quellen mit ICU (wie Android). Aufruf: python3 -I tools/icu_pruefung.py"""
import ctypes as C
import glob
import os
import re
import sys

WURZEL = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
QUELLEN = ["core/src/main", "vision/src/main", "app/src"]


def lade_icu():
    funde = glob.glob("/usr/lib/*/libicui18n.so.*") + glob.glob("/usr/lib/libicui18n.so.*")
    if not funde:
        sys.exit("libicui18n nicht gefunden")
    version = re.search(r"\.so\.(\d+)", funde[0]).group(1)
    i18n = C.CDLL(f"libicui18n.so.{version}")
    uc = C.CDLL(f"libicuuc.so.{version}")
    oeffne = getattr(i18n, f"uregex_open_{version}")
    oeffne.restype = C.c_void_p
    name = getattr(uc, f"u_errorName_{version}")
    name.restype = C.c_char_p
    return version, oeffne, name


def pruefe(oeffne, fehlername, muster):
    roh = muster.encode("utf-16-le")
    feld = (C.c_uint16 * (len(roh) // 2)).from_buffer_copy(roh)
    fehler = C.c_int(0)
    stelle = (C.c_uint8 * 72)()  # UParseError
    oeffne(feld, len(roh) // 2, 0, C.byref(stelle), C.byref(fehler))
    return None if fehler.value <= 0 else fehlername(fehler.value).decode()


ESCAPES = {"n": "\n", "t": "\t", "r": "\r", "b": "\b", "\\": "\\", '"': '"', "'": "'", "$": "$"}
LUECKE = re.compile(r"(?:\s+|//[^\n]*|/\*.*?\*/)*", re.S)
LITERAL = re.compile(r'"""(.*?)"""(?!")|"((?:\\.|[^"\\\n])*)"', re.S)


def literal(m):
    """Inhalt eines Kotlin-Stringliterals; None bei Vorlagen ($name, ${...})."""
    if m.group(1) is not None:
        return None if re.search(r"\$[A-Za-z_{]", m.group(1)) else m.group(1)
    text = m.group(2)
    if re.search(r"(?<!\\)\$[A-Za-z_{]", text):
        return None
    return re.sub(r"\\u([0-9a-fA-F]{4})|\\(.)",
                  lambda e: chr(int(e.group(1), 16)) if e.group(1) else ESCAPES.get(e.group(2), e.group(2)), text)


def muster_in(text):
    """Liefert (Position, Muster oder None) fuer Regex(...), Pattern.compile(...) und "...".toRegex()."""
    for start in re.finditer(r"\bRegex\s*\(|\bPattern\.compile\s*\(", text):
        pos, teile = start.end(), []
        while True:
            pos = LUECKE.match(text, pos).end()
            m = LITERAL.match(text, pos)
            teil = literal(m) if m else None
            if teil is None:
                teile = None
                break
            teile.append(teil)
            pos = LUECKE.match(text, m.end()).end()
            if text[pos:pos + 1] != "+":
                break
            pos += 1
        if teile is not None and text[pos:pos + 1] not in (",", ")"):
            teile = None
        yield start.start(), None if teile is None else "".join(teile)
    for m in LITERAL.finditer(text):
        if re.match(r"\s*\.toRegex\(", text[m.end():]):
            yield m.start(), literal(m)


def main():
    version, oeffne, fehlername = lade_icu()
    anzahl = schlecht = 0
    for quelle in QUELLEN:
        for pfad in sorted(glob.glob(os.path.join(WURZEL, quelle, "**", "*.kt"), recursive=True)):
            with open(pfad, encoding="utf-8") as f:
                text = f.read()
            for pos, muster in muster_in(text):
                anzahl += 1
                ort = f"{os.path.relpath(pfad, WURZEL)}:{text.count(chr(10), 0, pos) + 1}"
                fehler = "nicht pruefbar (kein reines Literal)" if muster is None else pruefe(oeffne, fehlername, muster)
                schlecht += fehler is not None
                print(f"{'FEHLER ' + fehler if fehler else 'OK'}  {ort}")
    print(f"ICU {version}: {anzahl} Muster, {schlecht} Fehler")
    sys.exit(1 if schlecht or not anzahl else 0)


if __name__ == "__main__":
    main()
