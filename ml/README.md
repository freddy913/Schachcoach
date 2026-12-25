# Figurenerkennung für Screenshots

Kleines CNN (272 909 Parameter), das eine Feldkachel in 13 Klassen einteilt.

- Datei: `modell/figuren_screenshot.tflite` (float32, ca. 1,1 MB, nur eingebaute TFLite-Operationen)
- Eingabe `[N,64,64,3]` float32, 0..1, **RGB**, volles Feld ohne Rand. N ist variabel
  (`resizeInput(0, [64,64,64,3])`, dann `allocateTensors()`).
- Ausgabe `[N,13]` Softmax: leer, P,N,B,R,Q,K, p,n,b,r,q,k. Die Temperatur ist bereits eingerechnet.
- Unsicher markieren: Konfidenz (Maximum) < **0,99**. Grenzen dieser Schwelle: `../berichte/D.md`.

## Nachbauen (CPU, Caches unter `/tmp/ml`, ca. 8 GB Platz)

```bash
pip install -r requirements.txt
python3 daten.py bauen                    # SVG laden/rendern, 420k + 200k Kacheln (ca. 25 min)
OMP_WAIT_POLICY=PASSIVE python3 training.py --minuten 50 --bilder 1000000
OMP_WAIT_POLICY=PASSIVE python3 training.py --daten train train2 --weiter --lr 1.2e-3 --minuten 25 --bilder 1000000
python3 export.py                         # PyTorch -> Keras (Gewichte kopiert) -> TFLite
python3 messen.py                         # Messung mit der TFLite-Datei
python3 daten.py kontakt                  # Sichtprüfung: /tmp/ml/kontakt_train.png
```

Die Datenerzeugung ist mit festen Saaten wiederholbar. Das Training endet zeit- oder mengenbegrenzt;
die Gewichte sind deshalb nicht bitgenau reproduzierbar.

Exportweg: Das Netz wird in Keras gleich aufgebaut, die PyTorch-Gewichte werden übertragen und über
SavedModel mit dem TensorFlow-Lite-Konverter gewandelt. `export.py` prüft die Ausgaben gegen PyTorch.
`onnx2tf` und `litert-torch` werden nicht gebraucht.

# Figurenerkennung für Fotos

`modell/figuren_foto.tflite` (float32, 1,75 MB, eingebaute TFLite-Operationen). **Lizenz: nur privat, nicht
kommerziell** (siehe `LIZENZEN_DATEN.md`).

- Eingabe `[N,96,64,3]` float32, 0..1, RGB: Feld mit halber Feldhöhe darüber (Kotlin: `Kacheln.foto(bild, fund)`).
- Ausgabe 0: `[N,13]` Softmax (leer, P,N,B,R,Q,K, p,n,b,r,q,k). Ausgabe 1: `[N,128]` Merkmale für
  `EingelerntesBrett`.
- Unsicher: Konfidenz < 0,99 (mit eingelerntem Brett < 0,9).

## Nachbauen (CPU, ca. 5 GB Platz unter `$FOTO`, Standard `/home/claude/foto`)

`$FOTO` braucht `chessred2k.zip` und `annotations.json` von 4TU.ResearchData.

```bash
python3 foto_daten.py entpacken                 # Fotos halbiert nach $FOTO/klein (ca. 1,1 GB)
python3 foto_daten.py bauen                     # Feldausschnitte nach $FOTO/arbeit (ca. 3,1 GB)
OMP_WAIT_POLICY=PASSIVE python3 foto_training.py --minuten 45
python3 foto_training.py --export
./foto_finder.sh val && ./foto_finder.sh test   # Brettfinder (JVM) messen
python3 foto_messen.py modell test modell/figuren_foto.tflite && ./foto_kette.sh test
python3 foto_messen.py einlernen modell/figuren_foto.tflite
```

`kotlin/FotoKacheln.kt` ist die Gegenprobe der Ausschnittgeometrie mit Fotos in voller Auflösung.

`messen_vision.py` prüft ein Modell auf den Screenshot-Testbildern von `vision`.
`daten.py bauen3` / `bauen_rest` gehören zu einem verworfenen Versuch (siehe `../berichte/D.md`) und
werden für das ausgelieferte Modell nicht gebraucht.
