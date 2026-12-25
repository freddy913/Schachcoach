# Figurenerkennung für Screenshots

Kleines CNN (272 909 Parameter), das eine Feldkachel in 13 Klassen einteilt.

- Datei: `modell/figuren_screenshot.tflite` (float32, ca. 1,1 MB, nur eingebaute TFLite-Operationen)
- Eingabe `[N,64,64,3]` float32, 0..1, **RGB**, volles Feld ohne Rand. N ist variabel
  (`resizeInput(0, [64,64,64,3])`, dann `allocateTensors()`).
- Ausgabe `[N,13]` Softmax: leer, P,N,B,R,Q,K, p,n,b,r,q,k. Die Temperatur ist bereits eingerechnet.
- Unsicher markieren: Konfidenz (Maximum) < **0,99**. Grenzen dieser Schwelle: `../berichte/D.md`.

## Zwei Modelle, nicht verwechseln
- **Ausgeliefert** (`modell/`, SHA-256 `28938424…`): auf allen 12 Sätzen trainiert. Es gibt für dieses Modell
  **keine unabhängige Quote** für fremde Figurensätze.
- **Messmodell** (`e37b7b37…`, nicht im Repo): gleiches Rezept ohne merida, pirouetti, fantasy. Nur seine Werte
  (dort 61,1 % Bretter) beschreiben die Verallgemeinerung.

## Nachbauen (CPU, Caches unter `/tmp/ml`, ca. 11 GB Platz)

```bash
pip install -r requirements.txt
export OMP_NUM_THREADS=1 OMP_WAIT_POLICY=PASSIVE
python3 daten.py bauen                    # 9 Sätze: 420k + 200k Kacheln und Validierung
python3 daten.py bauen_alle               # 3 weitere Sätze: 155k + 74k Kacheln
python3 training.py --daten train h1 --name end1 --minuten 80 --bilder 1000000
python3 training.py --daten train h1 train2 h2 --weiter --start /tmp/ml/end1.pt --name end2 \
        --lr 1.2e-3 --minuten 50 --bilder 630000
python3 export.py --gewichte /tmp/ml/end2.pt      # PyTorch -> Keras (Gewichte kopiert) -> TFLite
python3 messen.py --alle --saat 2027              # Messung mit der TFLite-Datei
python3 messen_vision.py                          # Screenshot-Testbilder von `vision`
```

Messmodell: `training.py --daten train --minuten 50 --bilder 1000000`, danach
`--daten train train2 --weiter --lr 1.2e-3 --minuten 25`, dann `messen.py` ohne `--alle`.

Die Datenerzeugung ist mit festen Saaten wiederholbar, das Training nicht bitgenau.

Exportweg: Das Netz wird in Keras gleich aufgebaut, die PyTorch-Gewichte werden übertragen und über
SavedModel mit dem TensorFlow-Lite-Konverter gewandelt. `export.py` prüft die Ausgaben gegen PyTorch.
`daten.py bauen3` gehört zu einem verworfenen Versuch (siehe `../berichte/D.md`).
