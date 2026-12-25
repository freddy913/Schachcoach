# Bericht Arbeiter D: Figurenerkennung Screenshots

## Ergebnis
`ml/modell/figuren_screenshot.tflite`, **1 100 920 Byte**,
SHA-256 `e37b7b377fddbcec15cd8ae754aea38dd98e0c89ed86abc1cb2b513d2efc366a`.

**Offen für die Integration:** `app/src/main/assets/figuren_screenshot.tflite` enthält bei Abgabe noch den
Zwischenstand (SHA-256 `8fbd10a7…`, vor der Verbesserung). Die Datei aus `ml/modell/` muss neu kopiert und die
APK neu gebaut werden. Ich habe `app/` nicht angefasst.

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
