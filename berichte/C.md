# Arbeiter C: Modul vision

Stand: 11 JUnit-Tests grün (`OUTDIR=/tmp/bauC tools/offline-test.sh vision`, OpenCV 4.6 Desktop). Nicht auf Android / OpenCV 4.14 ausgeführt. **Echte Fotos und Screenshots echter Apps wurden nicht getestet** – alle Bilder sind selbst erzeugt.

## API (`de.schachcoach.vision`)
- Eingabe überall: `Mat` in Kanalreihenfolge RGB, RGBA (Android `Utils.bitmapToMat`) oder Grau. **Nicht BGR.** Native Bibliothek lädt der Aufrufer.
- `FigurenErkenner.klassifiziere(felder: List<Mat>): Array<FloatArray>` – 64 Kacheln RGB CV_8UC3 64x64, je 13 Werte (leer,P,N,B,R,Q,K,p,n,b,r,q,k).
- `Brettfinder().finde(bild): Brettfund?` und `.ausEcken(bild, ecken)` (4 Punkte, beliebige Reihenfolge).
- `Brettfund(ecken, konfidenz, art: SCREENSHOT|FOTO, brett 512x512, homographie Bild->brett)`; `gibFrei()` durch den Aufrufer.
- `Kacheln.zerlege(brett, rand=0.0)`, `.erweitert(bild, fund, reihe, spalte, oben=0.5)` (64x96, für hohe Figuren auf Fotos), `.feldEcken(fund, reihe, spalte)` – Reihe/Spalte in **Bildreihenfolge**, nicht FEN.
- `Bilderkennung(finder, erkenner, schwelle=0.8, randzuschnitt=0.0)`: `erkenne(bild)`, `erkenne(bild, ecken)`, `erkenne(bild, fund)`.
- `Erkennung(klassen, konfidenzen, unsichereFelder, fen (nur Platzierung; null ohne Brett), drehung, ausrichtungSicherheit, ausrichtungQuelle, meldungen, rochade, ecken, art, brettKonfidenz, amZug)`; Indizes in FEN-Reihenfolge (0=a8). `gedreht(grad=180)` für den Drehknopf; Rochade und Meldungen werden neu berechnet.
- `Meldung`: KEIN_BRETT, UNSICHER, KOENIG_FEHLT, ZWEI_KOENIGE, BAUER_AUF_GRUNDREIHE, AUSRICHTUNG_UNSICHER. `dreheFelder(liste, grad)`.
- Für ml: Die Kacheln entstehen aus dem auf max. 1600 px verkleinerten Bild durch Warp auf 1024 und INTER_AREA auf 512 (volles Feld, kein Rand).

## Methode
- Screenshot: Kantenprofile in Streifen -> periodische Kämme (7 innere Linien) je Achse -> Prüfung über den Farbwechsel benachbarter Felder und die Kantenstützung -> Nachführen der 9+9 Linien. Größtes gutes Brett gewinnt; fortlaufendes Karomuster (Boden) wird verworfen.
- Foto (wenn Screenshot-Güte < 0,9): Canny + HoughLinesP -> Fluchtpunkte per RANSAC -> Entzerrung -> dieselbe Gittersuche mit freiem Seitenverhältnis -> Homographie iterativ an den Linien nachführen (Vorzeichen nach Schachmuster).
- Ausrichtung: 1. Feld oben-links muss hell sein (sonst 90°). 2. Rangziffern 8/1 über Löcher und Tintenmenge (innen oben-links/rechts, außen links/rechts). 3. Sonst Stellung (Könige, Bauern, Verteilung, K/D auf Ausgangsfeld).

## Messungen (2 Kerne, geteilt mit anderen Agenten)
Eckenfehler = größte der 4 Abweichungen in % der Feldgröße.

| Satz | Art | gefunden | Ecken < 3 % | Median / P90 |
|---|---|---|---|---|
| Entwicklung | Screenshot | 44/44 | 44/44 | 0,01 / 0,03 % |
| Entwicklung | Foto synthetisch | 22/22 | 22/22 | 1,20 / 1,94 % |
| Frisch (Seed 11406153, danach nichts geändert) | Screenshot | 40/40 | 40/40 | 0,01 / 0,04 % |
| Frisch | Foto synthetisch | 20/20 | 19/20 | 1,16 / 1,97 % |
| Frisch, zusätzlich gestört (0,6–0,9 verkleinert, JPEG 18–40, Helligkeit/Kontrast/Unschärfe) | Screenshot | 40/40 | 40/40 | 0,41 / 0,72 % |
| Frisch gestört | Foto synthetisch | 19/20 | 17/20 | 1,71 / 2,89 % |

- Negative: 0 Fehlfunde (6 Bilder je Satz: Text, Fliesen, einfarbig, Karoboden, Oberfläche, Zahlenraster).
- Ein erster frischer Satz wurde beim Verbessern der Fotonachführung angesehen und zählt deshalb nicht als unabhängig.
- Die frischen Sätze stammen aus **demselben Generator**: Sie zeigen, dass nicht auf einzelne Bilder optimiert wurde, nicht wie gut echte Bilder gehen. Die 0,01 % beruhen auf pixelscharf gerenderten Kanten.
- Ausrichtung mit Orakel-Figurenerkenner (ohne Modellfehler): alle ausgewerteten richtig (ausgewertet nur bei Eckenfehler < 25 %; bei den gestörten Fotos 18 von 18, der grobe Fehlfund fehlt darin).
- Laufzeit je Brettfund (Desktop-JVM): Screenshot ca. 75–430 ms, Foto ca. 0,6–1,9 s (je nach Last). Auf dem Handy ungemessen.

## Tatsächliche Testausgabe (letzter Lauf, VISION_EXTRA = frischer Satz)
```
Frisch Screenshot: 40 Bilder, gefunden 40, Ecken<3% 40 (100%), Fehler Median 0.01% P90 0.04% der Feldgroesse, 163 ms/Bild
  Ausrichtung richtig (Orakel-Figuren) 40/40, davon aus Koordinaten 14/14; falsch ohne Warnung 0
Frisch Foto (synthetisch): 20 Bilder, gefunden 20, Ecken<3% 19 (95%), Fehler Median 1.16% P90 1.97% der Feldgroesse, 1206 ms/Bild
  Ausrichtung richtig (Orakel-Figuren) 20/20, davon aus Koordinaten 13/13; falsch ohne Warnung 0
  daneben: [foto08.jpg(4%)]
Frisch Negative: 0 falsche Funde
Entwicklung Screenshot: 44 Bilder, gefunden 44, Ecken<3% 44 (100%), Fehler Median 0.01% P90 0.03% der Feldgroesse, 74 ms/Bild
  Ausrichtung richtig (Orakel-Figuren) 44/44, davon aus Koordinaten 18/18; falsch ohne Warnung 0
Entwicklung Foto (synthetisch): 22 Bilder, gefunden 22, Ecken<3% 22 (100%), Fehler Median 1.20% P90 1.94% der Feldgroesse, 1045 ms/Bild
  Ausrichtung richtig (Orakel-Figuren) 22/22, davon aus Koordinaten 10/10; falsch ohne Warnung 0
OK (11 tests)
```

## Entscheidungen
- Ecken sind Kantenkoordinaten (Pixel i reicht von i bis i+1), bezogen auf das Eingabebild.
- Eine 90°-Drehung wird immer über die Feldfarbe korrigiert, auch ohne Koordinaten.
- Konfidenz = 0,6·Farbwechsel + 0,4·Kantenstützung; `ausEcken` liefert 1,0; unter 0,75 -> UNSICHER.
- `art` = SCREENSHOT, wenn das Viereck achsenparallel ist (auch bei einem senkrecht aufgenommenen Foto).

## Schwächen
- Echte Fotos ungetestet; synthetische Figuren sind flache Aufsteller. Schlechtes Licht, Glanz, starke Schrägsicht, unruhiger Untergrund und hohe Figuren sind echte Risiken -> Eckenziehen in der App anbieten.
- Gestörte Fotos: 1 kein Fund, 1 grob falscher Fund (47 %), 1 knapp über 3 %. Die Konfidenz ist kein verlässlicher Schutz gegen Fehlfunde: Die App sollte das Raster vor der Analyse zeigen.
- Sehr schwacher Feldkontrast (Helligkeitsabstand < ca. 20) oder stark unruhige Holztextur -> kein Fund.
- Koordinaten nur über Ziffern 8/1, nur mit DejaVu-Schrift getestet; Buchstaben werden nicht gelesen. Ohne Ziffern und bei Endspielen ist die Ausrichtung geraten (Warnung).
- Speicherbedarf der Gittersuche ca. 25 MB bei 1600-px-Bildern.

## Hinweise an die Hauptsitzung
- Testbilder: `vision/src/test/resources/vision` (5,3 MB, inkl. `wahrheit.csv`), Generator `vision/testdaten/erzeugen.py` (lädt Figuren nach `/tmp/pieces`; braucht cairosvg).
- Die Testbilder enthalten gerenderte Figurensätze aus lila (cburnett, merida, chessnut, fantasy, rhosgfx). Lizenzen vor Aufnahme in `LIZENZEN.md` in lila `COPYING.md` prüfen (hier nicht geprüft).
