"""Modell auf den Screenshot-Testbildern des Moduls vision prüfen (Ecken aus wahrheit.csv).

Aufruf: python3 messen_vision.py [modell.tflite ...]
"""
import sys
from pathlib import Path

import cv2
import numpy as np

import daten as d
from messen import MODELL, Netz

ORDNER = Path(__file__).parent.parent / "vision/src/test/resources/vision"


def main():
    for pfad in sys.argv[1:] or [MODELL]:
        netz = Netz(pfad)
        richtig = bretter = n = 0
        fehler = []
        for zeile in (ORDNER / "wahrheit.csv").read_text().split():
            t = zeile.split(";")
            if t[1] != "shot":
                continue
            bild = cv2.cvtColor(cv2.imread(str(ORDNER / t[0])), cv2.COLOR_BGR2RGB)
            quelle = np.float32(t[5:13]).reshape(4, 2)
            ziel = np.float32([[0, 0], [512, 0], [512, 512], [0, 512]])
            warp = cv2.warpPerspective(bild, cv2.getPerspectiveTransform(quelle, ziel), (512, 512))
            kacheln = warp.reshape(8, 64, 8, 64, 3).swapaxes(1, 2).reshape(64, 64, 64, 3)
            y = []
            for c in t[2].replace("/", ""):
                y += [0] * int(c) if c.isdigit() else [d.KLASSEN.index(c)]
            if t[3] == "1":
                y = y[::-1]
            ist = netz(kacheln).argmax(1)
            ok = ist == np.array(y)
            richtig += ok.sum()
            bretter += ok.all()
            n += 1
            fehler += [f"{t[0]}:{d.KLASSEN[y[i]]}->{d.KLASSEN[ist[i]]}" for i in np.flatnonzero(~ok)]
        print(f"{Path(pfad).name}: {n} Screenshots, Felder {100 * richtig / (64 * n):.2f} %, Bretter {bretter}/{n}")
        print("  Fehler:", " ".join(fehler[:30]) or "keine")


if __name__ == "__main__":
    main()
