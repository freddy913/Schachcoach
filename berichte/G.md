# Arbeiter G: Fotos echter Bretter

## Ergebnis
Ziel „95 % Felder“ auf dem ChessReD2K-Testsatz erreicht. **Gilt nur für dieses eine Brett und diesen einen
Figurensatz.** Für andere Bretter ist die Quote unbekannt und vermutlich deutlich niedriger.
Nicht auf Android ausgeführt (nur x86: JVM mit OpenCV 4.6, Python mit LiteRT).

`ml/modell/figuren_foto.tflite`: 1 752 060 Byte, SHA-256
`97e0f3270e6a85f8151f07c89bc6afbc8a026cc14898a8fd3d928effd3d1d609`.
**Lizenz CC BY-NC-SA 4.0: nur privat; vor Weitergabe der App entfernen oder neu trainieren** (`ml/LIZENZEN_DATEN.md`).

## Methode
- Daten: ChessReD2K, offizielle Aufteilung nach Partien: train 1442 (14 Partien), val 330 (3), test 306 (3).
  Fotos auf 1512/1536 px halbiert. Test nie fürs Training oder zur Wahl von Stand, Temperatur, Schwelle-Vorschlag
  (auf val gewählt) oder Mischgewichten benutzt.
- Ausschnitte 64×96 wie `Kacheln.erweitert` (gleiche Matrix). Gegenprobe Kotlin/Python: im Mittel 1,5 Graustufen Abweichung.
- CNN, 436 k Parameter, 45 min auf CPU; seltene Klassen häufiger gezogen (~1/√Häufigkeit); Augmentierung:
  Versatz ±5 % Feld, Größe ±6 %, ±4°, waagerecht spiegeln, Unschärfe, Farbe, Gamma, Helligkeit, Rauschen.
- Brettfinder **unverändert** (Quote war gut, keine Verbesserungsrunde). Modell: ebenfalls keine, da Ziel erreicht.

## Brettfinder auf echten Fotos
Eckenfehler = größte der 4 Abweichungen in % der Feldbreite.

| Satz | Bilder | gefunden | < 10 % | < 20 % | Median / P90 (gefundene) |
|---|---|---|---|---|---|
| val | 330 | 96,4 % | 95,2 % | 95,8 % | 5,7 / 7,8 % |
| test | 306 | 97,4 % | 95,4 % | 96,7 % | 5,6 / 7,9 % |

Schwächster Fall: val Samsung 90/101 unter 20 %, test Huawei 95/103. JVM: ca. 0,9–1,2 s je Bild unter Last.

## Figurenerkennung, Testsatz (306 Bilder, TFLite-Datei)

| Messung | Felder | Bretter 0 Fehler | Bretter ≤ 1 Fehler |
|---|---|---|---|
| (a) wahre Ecken | 99,51 % (besetzt 98,65 %) | 81,0 % (248) | 94,4 % (289) |
| (b) Brettfinder + Modell | 96,67 % | 78,4 % (240) | 90,8 % (278) |
| (c) Ende zu Ende mit Kotlin-Ausrichtung (FEN) | **96,68 %** | **78,4 % (240)** | 90,8 % (278) |

val: (a) 99,53 / 75,2 / 95,2; (b) 95,66 / 70,3 / 91,5; (c) 95,14 / 68,5 / 89,7.
Ausrichtung richtig: test 297 von 298 gefundenen, val 310 von 318.
Nicht gefundene Bretter zählen in (b)/(c) mit 64 Fehlern; sie und grobe Fehlfunde machen den Großteil der Fehler aus.

Gegenprobe wie in der App (volle Auflösung, Kotlin-Finder + `Kacheln.foto`, jedes 7. Testbild = 44): 94,89 % Felder,
70,5 % Bretter fehlerfrei (dieselben 44 halbiert: 94,21 % / 70,5 %). Ohne Verkleinern wie `erweitert`: 94,89 %.

Nach Blickwinkel (test, Felder mit wahren Ecken / Kette; Bilder):
flach < 35° 99,08 / 95,78 (70) · mittel 35–55° 99,74 / 96,94 (226) · steil > 55° 97,34 / 96,56 (10, Bretter
fehlerfrei nur 40 / 30 %) · Sicht Weiß 99,57 / 93,61 (22) · Sicht Schwarz 99,54 / 99,28 (24) ·
seitlich 99,41 / 98,45 (137) · schräg 99,62 / 94,72 (123). Winkel grob aus der Homographie geschätzt.

Häufigste Verwechslungen (test, wahre Ecken, 95 Fehler): B→P 8, k→q 5, n→r 5, p→r 5, leer→p 5.
Schwächste Klassen: n 95,3 %, B 96,1 %.

## Schwelle
**Unsicher, wenn Konfidenz < 0,99** (wie bei Screenshots).

| test | Fehler markiert | richtige mitmarkiert | markiert je Brett |
|---|---|---|---|
| wahre Ecken | 93,7 % | 1,52 % | 1,26 |
| Kette | 74,5 % (Rest: Fehlfunde) | 1,69 % | 1,43 |

## „Mein Brett einlernen“
Prototypen (normierte Mittelwerte der 128 Merkmale je Klasse) aus 2 Fotos, gemischt mit der Softmax:
`0,3·p + 0,7·softmax(cos/0,05)`. Gewichte auf val gewählt.

Messung nur eingeschränkt möglich: je Testpartie 2 Fotos (Zug 0 und 1, wahre Ecken) als Stütze, 77 Abfragefotos;
„anderes Brett“ künstlich durch Farb- bzw. Formverzerrung.

| Verfremdung (test) | Felder ohne → mit | Bretter fehlerfrei ohne → mit |
|---|---|---|
| keine | 99,63 → 99,68 % | 86 → 86 % |
| Kanäle vertauscht | 93,16 → 93,83 % | 3 → 4 % |
| Grünstich | 99,25 → 99,25 % | 75 → 73 % |
| kontrastarm | 99,15 → 99,23 % | 66 → 71 % |
| dunkel | 99,21 → 99,17 % | 66 → 64 % |
| Figuren gestaucht | 88,92 → 94,03 % | 0 → 13 % |

Fazit: hilft messbar bei anderen Figurenproportionen (simuliert), sonst kaum. Ein echtes fremdes Brett mit anderen
Figurenformen ist **nicht** gemessen; das Ergebnis dort ist offen. Nicht als „passt sich an dein Brett an“ bewerben,
ohne es mit echten Fotos zu prüfen.
Schwelle im eingelernten Modus: 0,9 (gemischte Werte sind anders verteilt): unverfremdet 69 % der Fehler markiert,
0,38 je Brett; gestaucht 98 %, 14,6 je Brett.

## API für die App
**Modell** (nach `app/src/main/assets/figuren_foto.tflite` kopieren, nicht von mir gemacht):
Eingabe `[N,96,64,3]` float32 0..1 RGB; Ausgabe 0 `[N,13]` Softmax (leer,P,N,B,R,Q,K,p,n,b,r,q,k); Ausgabe 1
`[N,128]` Merkmale. N variabel (`resizeInput`). 64 Felder: ca. 70 ms auf x86 mit 1 Thread; Handy ungemessen.

Der vorhandene `Erkennungsdienst` lädt die Datei bereits bei `Art.FOTO`; `interpreter.run` liest nur Ausgabe 0.
Empfohlene Änderungen (nicht ausgeführt, `app/` unberührt):
1. Statt 64× `Kacheln.erweitert` (wandelt jedes Mal das ganze Bild um) `Kacheln.foto(bild, fund)` nehmen oder
   `Bilderkennung(finder, screenshot, 0.99, fotoErkenner = foto).erkenne(bild, fund, istFoto = …)`.
2. Bei Kamerabildern `istFoto = true`: senkrecht fotografierte Bretter gelten sonst als SCREENSHOT und gehen ins
   Screenshot-Modell.
3. Einlernen: Ausgaben mit `runForMultipleInputsOutputs` holen.

**`EingelerntesBrett`** (Modul vision, reine Rechnung):
- `lageGrundstellung(softmax /*64, Bildreihenfolge*/): Pair<Drehung, Güte>`; Güte < 0,2 → vermutlich keine Grundstellung.
- `grundstellungImBild(drehung): IntArray` – Sollklassen der 64 Ausschnitte.
- `lerne(merkmale: List<FloatArray>, klassen: List<Int>)` – beide Fotos zusammen (128 Einträge).
- `mische(softmax, merkmale): Array<FloatArray>` – vor Ausrichtung/Schwelle anwenden.
- `serialisiere(): ByteArray` / `lade(bytes)` (ca. 6,7 KB). Nach einem Modellwechsel neu einlernen.

**Geändert in vision:** `Kacheln.foto` (+ `FOTO_HOEHE`, `FOTO_KANTE`), `Bilderkennung` (optional `fotoErkenner`,
`erkenne(bild, fund, istFoto)`), neu `EingelerntesBrett.kt` und `EingelerntesBrettTest.kt`. 17 Tests grün.

## Schwächen
- Ein Brett, ein Figurensatz, drei Handys; Test-Partien stammen aus derselben Aufnahmeumgebung wie das Training.
- Wird das Brett nicht oder falsch gefunden, ist das ganze Ergebnis falsch: Ecken zeigen und ziehbar machen.
- Steile Draufsicht ist selten in den Daten (10 Testbilder) und schwächer.
- Eigene Beispielfotos (`beispiele/fotos`) und der Wölflein-Datensatz (403) wurden nicht gemessen.
- Ein zweites Modell zum Vergleich und Quantisierung wurden nicht versucht.

## Entscheidungen
- float32 ohne Quantisierung (1,75 MB < 6 MB).
- Netz in PyTorch trainiert, Gewichte nach Keras übertragen (Abweichung < 4e-6), dann TFLite.
- Brettfinder nicht geändert: kein Risiko für den Screenshot-Pfad.

## Nebenwirkung in der Bauumgebung
Gegen 20:10 hat der Kernel bei Speichermangel den Emulator und einen Gradle-Java-Prozess beendet, während mein
Training anlief. Daten: `/home/claude/foto/{klein,arbeit}` (4,2 GB, neu erzeugbar); Zip und Annotationen unverändert.

## Korrekturrunde V (nach pruefung_V.md; Modelle unverändert, `97e0…` / `e37b…`)

**Geändert**
- V1: Brettfinder verwirft Gitter, deren Ecken mehr als 0,2 Feld außerhalb des Bildes liegen oder bei denen eine
  Randreihe/-spalte weniger als 9 von 15 Nachbarpaaren im Schachmuster hat (`Gittersucher.randStimmt`).
  Gilt für Screenshot-Weg und achsenparallele Funde des Foto-Wegs -> KEIN_BRETT. Perspektivische Fotos werden
  nicht verworfen (das hätte 2 von 22 synthetischen Testfotos gekostet), sondern auf Konfidenz 0,7 (UNSICHER) gesetzt.
- V5: ohne Koordinaten AUSRICHTUNG_UNSICHER bei < 6 erkannten Bauern oder Sicherheit < 0,85 (Sicherheit dann ≤ 0,6).
- V6: ab 8 unsicheren Feldern zusätzlich AUSRICHTUNG_UNSICHER.
- V2: `lageGrundstellung` gibt Güte 0, wenn eines der 32 Mittelfelder nicht „leer“ ist.
- V8/V9 (neue API für app): `Bilderkennung.keinBrett()`, `Brettfinder.eckenGueltig(ecken)` (konvex, Seiten ≥ 64 px);
  `ausEcken` liefert bei ungültigen Ecken Konfidenz 0,0.
- V10: schmale Bilder (Kante mindestens 1 px) und 16-Bit-Bilder werfen nicht mehr.
- Neue Tests `KorrekturVTest.kt` (8; 6 schlugen vorher fehl). Alle 25 Tests grün.

**Vorher -> nachher**

| Messung | vorher | nachher |
|---|---|---|
| 64 Schnittbilder (shots2): Funde / davon Lage oder Stellung falsch | 34 / 23 lt. Prüfung | 0 / 0 |
| 8 Schnittbilder (shots) | 6 Funde, 4 falsch herum | 1 Fund (`schnitt_06`, 0,15 Feld fehlt: Figuren richtig, um 180° gedreht, gewarnt) |
| Lage falsch ohne Ausrichtungswarnung (shots, 132) | 3 | 0 |
| Lage falsch ohne Ausrichtungswarnung (shots2, 208) | 9 | 0 |
| richtige Lage trotzdem gewarnt (shots / shots2) | 5 / 19 | 33 / 34 |
| übrige Screenshot-Gruppen (Felder, Bretter, Funde) | – | unverändert |
| Foto val: gefunden / < 20 % | 96,4 / 95,8 % | unverändert, Ecken identisch |
| Foto test: gefunden / < 20 % | 97,4 / 96,7 % | unverändert, Ecken identisch |
| Foto neu als UNSICHER markiert (val / test) | – | 4 / 2 |
| Foto test Ende zu Ende (Felder / Bretter) | 96,68 / 78,4 % | unverändert; Ausrichtungswarnung bei 11 von 298 |
| Einlernen: echte Grundstellung angenommen (val + test) | 6 / 6 | 6 / 6 |
| Einlernen: andere Stellung bis Zug 12 angenommen (val + test) | 27 / 72 | 0 / 72 |

**Offene Schwächen**
- Mehr Ausrichtungswarnungen bei richtiger Lage (Preis von V5).
- Gedrehte Screenshots (90°/180°) werden nicht korrigiert, nur gemeldet.
- Perspektivisches Foto mit abgeschnittener Reihe kann weiter verschoben gelesen werden (nur UNSICHER).
- Brett muss etwa 27 % der kurzen Bildseite ausmachen (V7). Andere Karomuster führen zu KOENIG_FEHLT (V11).
- Einlernen: Nutzen unbelegt, die App soll es nicht von sich aus anbieten (V12).
- Zur „Ziel erreicht“-Aussage gehört die eigene Gegenprobe in voller Auflösung: 94,89 % Felder (44 Fotos).
- Screenshots (V3): Trainingssätze 99,99 % / 99,4 %; fremde Sätze 98,91 % Felder / 65 % Bretter;
  echte Screenshots fremder Apps nicht gemessen. Kein neues Endmodell in den Assets, daher kein Neulauf nötig.
