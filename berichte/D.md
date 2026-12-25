# Bericht Arbeiter D: Figurenerkennung Screenshots

## Ergebnis
`ml/modell/figuren_screenshot.tflite`, **1 100 920 Byte**,
SHA-256 `e37b7b377fddbcec15cd8ae754aea38dd98e0c89ed86abc1cb2b513d2efc366a`.

**Ausgeliefert** in `ml/modell/` und `app/src/main/assets/` (identisch). Die APK muss danach neu gebaut werden.
Das ausgelieferte Modell ist das ohne Holdout trainierte; die Messwerte unten gelten also genau für diese Datei.

Zusätzlich auf den Screenshot-Testbildern `vision/src/test/resources/vision` (Ecken aus `wahrheit.csv`,
`ml/messen_vision.py`): **44/44 Bretter, 100 % Felder**. Das sind erzeugte Testbilder, keine fremden Apps.

## Methode
- Kacheln selbst erzeugt: 420 000 + 200 000 (zweite Stufe mit verzerrten Figurenformen), 9 lichess-Sätze
  (Lizenzen: `ml/LIZENZEN_DATEN.md`). Brettfarben, Holz/Marmor/Verlauf, Markierungen, Punkte, Ringe, Pfeile,
  Koordinaten, Cursor, Nachbarfiguren, Versatz bis ±6 %, 24–180 px, JPEG 25–100, Umfärbungen.
- CNN mit 7 Faltungen + 1x1 + Dense, 272 909 Parameter. PyTorch auf CPU, 50 min + 25 min.
  Zwischenstand nur nach Validierung auf Trainingssätzen gewählt (99,69 % Kacheln).
- Export: Gewichte in gleich gebautes Keras-Netz, TFLite-Konverter; Abweichung zu PyTorch < 2e-6.
- Temperatur 0,65, auf Validierungskacheln angepasst, im Modell enthalten.
- Zurückgehalten, vor dem ersten Training festgelegt: merida (üblich), pirouetti (flach, modern), fantasy (verziert).

## Messwerte (TFLite-Datei, ganze erzeugte Bretter, Ecken-Versatz ±3 %, Saat 7)

| Gruppe | Bretter | Felder | besetzte Felder | ganze Bretter | Ziel 99 % / 90 % |
|---|---|---|---|---|---|
| bekannte Sätze (9) | 1080 | 99,99 % | 99,99 % | 99,4 % | erreicht |
| zurückgehalten gesamt | 360 | 96,75 % | 90,30 % | 61,1 % | **verfehlt** |
| – merida | 120 | 99,90 % | 99,69 % | 95,0 % | erreicht |
| – fantasy | 120 | 99,56 % | 98,65 % | 88,3 % | Bretter knapp verfehlt |
| – pirouetti | 120 | 90,79 % | 72,76 % | 0,0 % | **deutlich verfehlt** |

Stresstest ±6 % (40 Bretter je Satz, Saat 11): bekannt 99,97 % / 98,6 %; zurückgehalten 96,81 % / 61,7 %
(merida 97,5 %, fantasy 87,5 %, pirouetti 0 % Bretter).

Eine gezielte Verbesserung (Formverzerrung, Feintuning), vorher → nachher: bekannt Bretter 99,7 → 99,4 %;
merida 97,5 → 95,0 %; fantasy 81,7 → 88,3 %; pirouetti unverändert 0 %. Unbekannt Felder 96,73 → 96,75 %.
Also kaum Gewinn; nur die Unsicherheit bei fremden Sätzen ist besser (für 95 % markierte Fehler müssen
22 % statt 88 % der richtigen Felder mitmarkiert werden). Weitere Versuche unterlassen: Die Fehler hängen am
Figurenentwurf von pirouetti, und an zurückgehaltenen Sätzen darf nicht trainiert werden. Die Idee zur
Verbesserung entstand aus den Fehlern auf diesen Sätzen; der Wert „zurückgehalten“ nach der Verbesserung ist
deshalb nicht mehr ganz unberührt.

## Zweiter Verbesserungsversuch (verworfen)
Stufe 3 (`daten.py bauen3`, 220 000 Kacheln): stärkere Verzerrung und Scherung, Strichstärke per Morphologie,
einfarbig ohne Innenlinien bzw. nur Umriss, weitere Farbtöne, 3D-Verlauf, mehr Schatten, Größe 70–105 %.
14 min Feintuning vom ausgelieferten Stand, nur auf den 9 Trainingssätzen. Gleiche Messbretter (±3 %):

| | ausgeliefert (vorher) | Stufe 3 (nachher) |
|---|---|---|
| bekannt Felder / Bretter | 99,99 % / 99,4 % | 99,96 % / 98,1 % |
| zurückgehalten Felder / Bretter | 96,75 % / 61,1 % | 96,42 % / 50,8 % |
| merida / fantasy / pirouetti Bretter | 95,0 / 88,3 / 0 % | 96,7 / 55,8 / 0 % |
| vision-Screenshots | 44/44 | 43/44 |
| richtige Felder markiert bei 95 % markierten Fehlern (fremde Sätze) | 22 % | 11 % |

Die Verallgemeinerung wurde schlechter, deshalb bleibt das alte Modell. Nur die Unsicherheit wurde brauchbarer.
Vermutete Ursache (nicht geprüft): Die starke Streuung kostet bei 272 909 Parametern Trennschärfe.

Weitere freie Sätze: ungenutzt sind nur mono (einfarbige cburnett-Variante) und letter (Buchstaben); beide
bringen keine neuen Formen. Alle anderen sind NC, unfrei oder ungeklärt.

**Nicht gemacht:** ein Modell mit allen 12 Sätzen, weil es an die Bedingung „Verbesserung gemessen“ geknüpft war.
Es wäre bei merida, fantasy, pirouetti vermutlich besser, hätte aber keine unabhängige Quote mehr
(`daten.py bauen_rest` erzeugt die Zusatzkacheln, ca. 6 min; Feintuning ca. 15 min).

## Verwechslungen (volle 13x13-Matrix: Ausgabe von `messen.py`)
- bekannt: 7 Fehler auf 69 120 Feldern (4 leer→Figur, 2 P→p, 1 B→b).
- zurückgehalten: 749 auf 23 040, fast alle pirouetti/fantasy: B→P 152, b→p 149, K→R 118, k→r 117,
  q→r 69, Q→R 68, p→P 34.

## Kalibrierung und Schwelle
**Vorschlag: unsicher, wenn Konfidenz < 0,99.**

| Gruppe (±3 %) | Fehler markiert | richtige fälschlich markiert | markiert je Brett |
|---|---|---|---|
| bekannt | 100 % (7 von 7) | 0,21 % | 0,14 |
| zurückgehalten | **39,4 %** | 1,27 % | 1,60 |
| zusammen | 39,9 % | 0,47 % | 0,51 |

- ≥ 95 % aller Fehler (zusammen) verlangt < 0,9993: dann 19 % der richtigen Felder markiert, 12,6 je Brett
  (bei ±6 %: < 0,9994, 37 %). Als Markierung unbrauchbar.
- Bei bekannten Sätzen ist das Ziel erfüllt (kleine Fehlerzahl, also unsicher geschätzt).
- **Bei fremden Figurensätzen ist die Konfidenz nicht verlässlich:** viele Fehler mit > 0,99. Die App sollte
  zusätzlich Schachregeln prüfen (Könige, Bauern auf Grundreihe, Figurenzahl) und das Ergebnis immer zur
  Korrektur zeigen. ECE: bekannt 0,0007, zurückgehalten 0,029.
- Die Schwelle wurde an den Messbrettern selbst abgelesen.

## Laufzeit
64 Felder: 40–60 ms auf diesem x86-Server (1 Thread, unter Fremdlast). **Auf einem Handy nicht gemessen**;
das Ziel < 200 ms ist wahrscheinlich, aber unbelegt.

## Schwächen
- Alle Messbilder sind selbst erzeugt, mit denselben Zeichenfunktionen für Farben, Pfeile und Koordinaten wie
  im Training. Echte Screenshots (chess.com-Figuren, fremde Apps) sind nicht gemessen; die Werte für
  „bekannt“ sind eine Obergrenze.
- Stark abweichende Figurenentwürfe (wie pirouetti): Läufer↔Bauer, König/Dame↔Turm.
- Nur 9 Trainingssätze, weil viele lichess-Sätze NC oder ungeklärt sind.
- Ein fertiges Modell unter Einschluss der drei zurückgehaltenen Sätze wäre bei merida/pirouetti/fantasy
  vermutlich besser, wäre aber an ihnen nicht mehr messbar. Nicht gemacht.

## Entscheidungen
- float32 ohne Quantisierung: 1,1 MB liegt weit unter 3 MB.
- Keras-Nachbau statt onnx2tf/litert-torch: wenige Zeilen, prüfbar, keine weitere Konverterkette.
- Kleines Netz und 1 Trainingsthread wegen ausgelasteter 2 Kerne.
- CC-BY-SA (shapes) und als ungeklärt eingestufte Sätze nicht verwendet.

## Fotos echter Bretter
Nicht Teil dieser Arbeit, kein Skript angelegt. Nötig wären: Zugriff auf einen offenen Datensatz (ChessReD bei
data.4tu.nl oder Wölflein/Arandjelović bei osf.io) mit geprüfter Lizenz, Ausschnitte je Feld aus den
annotierten Brettecken (bei Fotos höhere Kachel wegen überragender Figuren), ein eigenes, vermutlich größeres
Netz und eine Messung auf getrennten Testfotos, möglichst mit GPU.
