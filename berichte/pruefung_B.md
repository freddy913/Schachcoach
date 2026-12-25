# Prüfung B: `core/.../engine`, `.../feedback`, `.../auswertung`

Unabhängige Prüfung gegen AUFTRAG.md (Teil A §4, §7; Teil B 4–8, 10) und `berichte/B.md`.
Gegenproben unter `/tmp/pruefB` (Quellen `src/*.kt`, `orakel.py`), Stockfish 19, Threads=1. Repo-Quellcode unverändert.

**Ergebnis: nicht abnahmefähig.** 5 blockierende Befunde (sachlich falsche Aussagen), 7 wichtige, 6 kleine.
Engine-Anbindung, Vorzeichen, Matt-Umrechnung und Formeln sind in Ordnung; die Fehler liegen in den Textregeln.

Ausgewertete Partien:
- drei reale: Napoleon – „Türke“ 1809 (grobe Fehler), D. Byrne – Fischer 1956 (Meisterpartie), Morphy – Herzog/Graf 1858. Zugfolgen aus dem Gedächtnis (lichess gesperrt), alle Züge vom PGN-Import als legal gelesen. 700 ms je Stellung, alle Aussagen gelesen.
- 24 erzeugte Schwachspieler-Partien (Stockfish Skill 0/4 plus Zufallszüge, 2105 Halbzüge, 120 ms je Stellung), maschinell mit python-chess gegengeprüft, Stichproben am Brett gelesen.

## Blockierend

### 1. „In Sicherheit“, obwohl die Figur weiter hängt (Zug gibt Schach)
`feedback/ZugMerkmale.kt:55-61` (`gut.rettet`, `idee.rettet`), `feedback/ZugBewerter.kt:112-114` (`alternative.sicher`), Ursache `feedback/Merkmale.kt:45-65`.
`tauschwert` zählt nur legale Schlagzüge. Steht der Gegner im Schach, kann er die hängende Figur nur diesen einen Zug lang nicht nehmen; der Code hält sie für gerettet.

Byrne – Fischer, 16...Rfe8+ (`r4rk1/pp3pbp/1qp3p1/2B5/2BP2b1/Q1n2N2/P4PPP/3RK2R b K - 1 16`):
```
16... Rfe8+  GUT V=1.6 +2.86→+2.64
      - [gut.rettet] Du bringst deine Dame auf b6 in Sicherheit.
```
Falsch: Lc5 greift b6 weiter an, 18.Lxb6 schlägt sie zwei Züge später. Es ist das berühmte Damenopfer.
Napoleon – Türke, 13...Nf3+ (`r3k2r/ppp2ppp/3p4/2b1p3/3nP2q/PB4Pn/1PPP1P1K/RNB1QR2 b kq - 0 13`): „Du bringst deine Dame auf h4 in Sicherheit.“ Der Bauer g3 greift h4 weiter an.
Alternative, `r2qr1k1/p1p2pp1/Ppbb1n1p/2n1p3/2B1P3/1QP2N1P/1P1N1PP1/R1B2RK1 w - - 3 15`: „Nach Lxf7+ wäre keine deiner Figuren unzureichend gedeckt.“ Die Dame b3 bleibt vom Springer c5 angegriffen.
Häufigkeit: 5 von 18 `gut.rettet` in den drei realen Partien. In den 24 erzeugten Partien 35 von 178 `gut.rettet`, 27 von 141 `idee.rettet`, 10 von 73 `alternative.sicher` (Kriterium: nach mindestens einer legalen Schachabwehr ist die Figur weiter mit Gewinn schlagbar).
**Vorschlag:** Gibt der Zug Schach, `rettet` und `alternative.sicher` weglassen. Testfall 16...Rfe8+ aufnehmen; kein Test in `AussagenTest.kt` deckt Schachgebote ab.

### 2. „Zurückschlagen … stellst damit das Material wieder her“ ist oft falsch
`feedback/ZugMerkmale.kt:33-37`, Texte `feedback/DeutscheTexte.kt:25,37`. Geprüft wird nur `netto >= zurueck`, nicht die Bilanz.

a) Damengewinn als Ausgleich, 1.e4 d5 2.exd5 Dxd5 3.Sc3 Dxg2 4.Lxg2 (300 ms):
```
4. Bxg2  BESTER V=0.0 +10.34→+9.71
      - [gut.zurueckschlagen] Du schlägst die Dame auf g2 zurück und stellst damit das Material wieder her.
  ST In Zug 4 hast du mit Lxg2 den besten Zug gefunden.
```
Weiß gewinnt eine Dame für einen Bauern. Der echte taktische Gewinn fehlt außerdem bei den Stärken.
b) Napoleon – Türke, 24.bxc3 (`r3k2r/ppp2ppp/3p4/4p3/4P3/PBbP4/1PP3q1/R1B1K1n1 w kq - 0 24`): gleicher Satz, obwohl Weiß Dame und Turm zurückliegt und nächsten Zug matt ist.
c) Byrne – Fischer, Alternative 29.Nxe1: „… stellt das Material wieder her“, Weiß bleibt weit zurück.
Häufigkeit (erzeugte Partien): nach 14 von 56 `gut.zurueckschlagen` und 12 von 38 `idee.zurueckschlagen` liegt die Seite weiter hinten.
**Vorschlag:** Netto > Wert des Verlusts: `schlag` melden. Sonst nur „Du schlägst … zurück.“; den Zusatz nur bei Bilanz 0.

### 3. Falsches Feld bei Umwandlung, Rochade und en passant
`feedback/ZugMerkmale.kt:58` (nur `bedroht.feld == z.from` behandelt, Figurenart bleibt Bauer) und `:34` (`opfer` immer auf `z.to`).
```
8/r3P1k1/8/8/8/8/6K1/8 w - - 0 40, e8=Q
      - [gut.umwandlung] Dein Bauer wird zu einer Dame.
      - [gut.rettet] Du bringst deinen Bauern auf e8 in Sicherheit.          <- dort steht eine Dame
4k3/pb3p2/5p2/8/8/8/PPP2P1P/4K2R w K - 0 10, O-O
      - [gut.rettet] Du bringst deinen Turm auf h1 in Sicherheit.            <- der Turm steht auf f1
4k3/6pp/8/8/2pPp3/8/8/4K3 b - d3 0 20, exd3 e.p.
      - [gut.schlag] Du schlägst den Bauern auf d3 …                         <- der Bauer stand auf d4
```
Dasselbe als Alternative („Der Zug sichert deinen Bauern auf e8.“).
**Vorschlag:** Bei Umwandlung kein `rettet`; bei Rochade das neue Turmfeld; bei e. p. Feld weglassen oder echtes Feld nennen.

### 4. „Taktische Gelegenheit genutzt“ für gewöhnliche Eröffnungs- und Tauschzüge
`auswertung/Auswertungslogik.kt:59,69`: jedes `gut.schlag`, `gut.fesselung` oder `gut.gabel` gilt als Stärke.
```
1.d4 d5 2.c4 dxc4 3.e3 e6 4.Lxc4 Sf6 5.Sf3 Le7 6.O-O O-O
  Schwarz: • In Zug 2 hast du mit dxc4 eine taktische Gelegenheit genutzt.   (Angenommenes Damengambit)
  Weiß:    • In Zug 4 hast du mit Lxc4 eine taktische Gelegenheit genutzt.   (Rückgewinn des Gambitbauern)
Morphy-Partie, Schwarz:
           • In Zug 5 hast du mit dxe5 eine taktische Gelegenheit genutzt.   (Rückschlag; Schwarz steht mit -1,6 schlecht)
```
Verstößt gegen „kein pauschales Lob“ und „jede Aussage muss auf einem berechneten Merkmal beruhen“. Es ist die zweite Stärke der Liste, also fast immer sichtbar.
**Vorschlag:** Nur zählen, wenn die Bilanz gegenüber der Stellung vor den letzten 2–4 Halbzügen und nach der Engine-Fortsetzung um mindestens 2 steigt oder der beste Zug den zweiten in MultiPV deutlich schlägt.

### 5. „Springer und Läufer noch kaum entwickelt“, obwohl es keine gibt
`feedback/ZugMerkmale.kt:124-126`: `entwickelteLeichtfiguren < 2` gilt auch bei null Leichtfiguren. Eigene FENs beginnen meist mit Zugnummer 1.
```
3rk3/ppp3pp/8/8/8/8/PPP3PP/3QK3 w - - 0 1, Qd3
      - [entwicklung.dame_frueh] Du ziehst die Dame früh, obwohl deine Springer und Läufer noch kaum entwickelt sind.
```
**Vorschlag:** Mindestens zwei eigene Leichtfiguren auf ihren Ausgangsfeldern verlangen.

## Wichtig

### 6. „Verpasstes Matt“, obwohl das Matt weiter erzwungen ist
`feedback/ZugBewerter.kt:74`: Es genügt, dass die kurze Nachsuche kein Matt meldet. Auch die Voranalyse wird nicht genutzt: Führt MultiPV den gespielten Zug selbst als Matt, kommt trotzdem `matt.verpasst` (synthetisch geprüft).
Bei 120 ms fand eine 3-s-Suche nach 14 von 18 gemeldeten Zügen weiter ein erzwungenes Matt. 11 dieser Stellungen mit dem Standard von 700 ms wiederholt: noch 6 Meldungen, zum Beispiel
```
31. Qxe8  BESTER V=0.0 M7→+23.23   FEN 4r3/1p1nbQ1p/2pk4/P3p1p1/2P3P1/4PP2/P2P1R2/BR4K1 w - - 0 31
      - [matt.verpasst] Du hattest ein erzwungenes Matt in 7 Zügen: Txb7 hätte es eingeleitet.
3-s-Suche nach Qxe8: Matt in 8
```
Folge: falscher Schwerpunkt „verpasstes Matt“. Auf dem Handy ist die Suche eher flacher.
**Vorschlag:** Vor `matt.verpasst` MultiPV der Voranalyse prüfen und einmal gezielt länger nachsuchen; findet sich ein Matt, `matt.laenger` verwenden.

### 7. „Bester Zug“ und verpasstes Matt zugleich, ohne Pfeil
`feedback/ZugBewerter.kt:102`: Bei Verlust < 0,5 ist `alternative` null. In 8 von 18 Fällen (erzeugte Partien) steht „Bester Zug“ neben „Du hattest ein erzwungenes Matt …“, und der Mattzug bekommt keinen Pfeil (Teil B 6). Beispiel oben (31.Qxe8). Die Einstufung folgt der Tabelle, widerspricht sich für den Nutzer aber.
**Vorschlag:** Bei `mattVerpasst` oder `matt.laenger` immer eine Alternative liefern und höchstens „Guter Zug“ vergeben.

### 8. „Schnelleres Matt“ mit gleicher oder größerer Zahl
`feedback/ZugBewerter.kt:83-88`: Eine Zahl zählt nach, die andere vor dem Zug.
Byrne – Fischer, 37...Bb4+:
```
      - [matt.eingeleitet] Du hast jetzt ein erzwungenes Matt in 4 Zügen.
      - [matt.laenger] Es gab ein schnelleres Matt in 4 Zügen: Te2+.
```
In den realen Partien 3 von 5, in den erzeugten 38 von 60 `matt.laenger`.
**Vorschlag:** Text wie „Mit Te2+ wäre das Matt einen Zug früher gekommen.“ und nur bei mindestens 2 Zügen Unterschied (sonst Suchrauschen).

### 9. Lob für Zugserien in schon verlorener Stellung
`auswertung/Auswertungslogik.kt:81-92`. Napoleon als Weiß:
```
• Von Zug 12 bis Zug 24 hast du 13 Züge in Folge ohne Ungenauigkeit gespielt.
• Bei 14 von 23 Zügen hast du den besten Zug gefunden.
```
Genau in dieser Serie wird er mattgesetzt; ab -9 (unter 4 % Gewinnchance) kann der Verlust gar nicht mehr 5 erreichen. Byrne bekommt ebenso „Von Zug 19 bis Zug 41 … 23 Züge in Folge“. Rechnerisch wahr, aber nicht ehrlich im Sinn von Teil B 7.
**Vorschlag:** Züge mit Gewinn% vor dem Zug unter etwa 10 oder über 95 nicht zählen.

### 10. Schwerpunkt „Material gekostet“ ohne Materialverlust
`auswertung/Auswertungslogik.kt:128`: `fesselung.eigene` allein führt zu MATERIAL. Eigene Gegenprobe ohne `material.verlust`:
`nur Fesselung -> [Material zusammenhalten: 1 Zug hat Material gekostet.]`
**Vorschlag:** `fesselung.eigene` dort streichen.

### 11. Schwerpunkt „Entwicklung oder Zentrum vernachlässigt“ für Entwicklungszüge
`auswertung/Auswertungslogik.kt:129-130` prüft nur die Alternative, nicht den gespielten Zug. In den erzeugten Partien 8 Fälle, zum Beispiel 5...Be7 (Alternative Lg7) in `r1bqkbnr/pppp3p/2n3p1/4pp2/2P5/1PN1P2P/P2P1PP1/R1BQKBNR b KQkq - 0 5`.
**Vorschlag:** Nicht zuordnen, wenn der gespielte Zug selbst entwickelt, rochiert oder ein Zentrumsfeld besetzt.

### 12. `beenden()` während des Engine-Starts wirkt nicht, der Prozess bleibt
`engine/UciEngine.kt:177-182`; `verbindung` wird erst am Ende von `bereit()` gesetzt (`:207`).
```
beenden nach 2ms: Suche lief normal zu Ende; Prozesse uebrig: 1      (ebenso nach 20, 60 und 120 ms)
```
KDoc und B.md versprechen `EngineFehler`. Wechselt die App beim Start in den Hintergrund, bleibt ein Stockfish-Prozess zurück.
**Vorschlag:** Verbindung sofort merken oder ein `beendet`-Merkmal setzen, das `bereit()` prüft.

## Klein

13. **Sofortiges `stopp()` → leeres Ergebnis.** 5 von 100 Versuchen lieferten `varianten=[]` mit `abgebrochen=true`; `MattPfad.kt:41` macht daraus `KeinMatt(varianten=[], abgebrochen=true)`. Die App darf dann nicht „Kein erzwungenes Matt gefunden“ zeigen (hier war es ein Matt). `ZugBewerter.bewerte` wirft in diesem Fall. Vorschlag: im KDoc festhalten, App prüfen.
14. **Verweis ins Leere.** `DeutscheTexte.kt:74`: „Die Punkte unten zeigen, wo du ansetzen kannst.“ steht auch, wenn darunter „kein klarer Trainingsschwerpunkt“ folgt (Partie ohne eigenen Zug, leere Partie).
15. **Missverständlich.** `DeutscheTexte.kt:78`: „Nach 1 Zug stand eine Figur unzureichend gedeckt.“ liest sich als Zeitpunkt. Besser: „Bei 1 Zug blieb danach …“.
16. **Umwandlung als Materialverlust.** `ZugMerkmale.kt:108`: `8/8/8/8/8/1k6/1p1B4/1K6 w`, Bc3: „verlierst du Material im Wert von 11 Bauerneinheiten“. Verloren geht ein Läufer (3), 8 sind die gegnerische Umwandlung.
17. **Überflüssig nach Matt.** `ZugBewerter.kt:112`: „Dieser Zug setzt sofort matt. Nach Dxa8# wäre keine deiner Figuren unzureichend gedeckt.“ Ebenso „Dxc1# war noch etwas genauer.“ bei verpasstem Matt in 1.
18. **Begründung fehlt.** 374 von 1007 „Bester Zug“-Bewertungen haben gar keinen Text (z. B. 11...Na4 und 17...Be6 bei Fischer). 66 von 396 Fehlzügen nennen nur „X war besser: a % statt b %“, auch der Patzer 11.Bg5. Laut Teil A zulässig („lieber eine Aussage weniger“), aber dünn für Teil B 6.

## Geprüft und in Ordnung

- Eigener Bau; vorhandene Tests: `OK (82 tests)`, 98,9 s.
- **Perspektive:** Wertungen vor/nach dem Zug stimmen für Weiß und Schwarz, auch ab FEN mit Schwarz am Zug. Eigenes Matt 100, gegnerisches 0. `gegner.zug` und `wendepunkt.gegner` richtig gedreht.
- **Formeln und Grenzen** entsprechen Teil A §4 (Code gelesen, Werte in den Logs plausibel).
- **Sonderfälle:** Mattzug (100 %, kein Verlust), Patt aus Gewinnstellung (Patzer, beide Aussagen richtig), verpasstes Matt in 1 mit Schwarz, einziger legaler Zug, Umwandlung mit Matt, Unterverwandlung, Ende mit K gegen K.
- **Kurze Partien:** 0 Züge, 1 Zug, Narrenmatt aus beiden Sichten: kein Absturz, höchstens drei Schwerpunkte.
- **MultiPV** mit 1 und 2 legalen Zügen: richtige Zahl Varianten, keine Dubletten.
- **Matt-Pfad:** Matt in 1, 3, 6 und 10 (KQK) vollständig bis zum Matt, alle Züge legal; „wird mattgesetzt“, Matt, Patt und „kein Matt“ getrennt. Zu kurze Suche meldet ehrlich kein Matt.
- **Abbruch und neue Suche:** 150 von 150 richtig (Stellung, Variantenzahl, Legalität), höchstens 104 ms.
- **Absturz:** Prozess dreimal während der Suche getötet: `EngineFehler`, nächster Aufruf läuft. Fehlende Datei und Programm ohne UCI: `EngineFehler`.
- **Gabel, Fesselung, hängende Figuren:** Feld- und Angriffsangaben maschinell ohne Fehler (2 Treffer bei `figur.*` waren Fehlalarme des Prüfers bei Schachgeboten; beide am Brett kontrolliert). 11 `gut.gabel`/`gabel.erlaubt`-, 8 Fesselungs- und 12 `figur.*`-Stichproben am Brett stimmen.
- **Sprache:** Du-Form durchgehend, Fälle und Artikel richtig, keine Abwertung außer den vorgegebenen Einstufungen, jeder Schwerpunkt mit konkreter Übung. Ohne frühere Partien kein Vergleich.

## Nicht geprüft
Android/ARM, tatsächliche Spielstärke bei Skill/Elo, Stellungswiederholung und 50-Züge-Regel in der Auswertung (B.md nennt die Wiederholung selbst als Schwäche).
