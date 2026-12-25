# Bericht Arbeiter A: core/schach und core/rekonstruktion

## Öffentliche API
Paket `de.schachcoach.core.schach`
- `FenPruefer.pruefe(text): FenErgebnis` (Ok(fen) | Fehler(List<StellungsFehler>)); `GRUNDSTELLUNG_FEN`
- `Stellungsentwurf(felder, amZug, rochade, enPassant)`: setze, entferne, mitZugrecht, mitRochade(r, an), mitEnPassant, moeglicheRochaden(), rochadeAusGrundstellung(), moeglicheEnPassant(), platzierung(), toFen(halbzuege, zugnummer), pruefe(); companion leer(), grundstellung(), vonFen(text)?
- `Zuege`: legaleZuege(fen, von?), anwenden(fen, zug), art(fen, zug): Set<Zugart>, san(fen, zug), sanDeutsch(san), vonSan(fen, text)?, nachUci(zug), vonUci(fen, uci)?, status(fen, verlaufFens): Status(zustand, imSchach, amZug, ergebnis)
- `Zugbaum(startFen)`: stand: ZugbaumStand, startFen, aktuell, tags, setzeTag, zieh(Move)?, ziehSan, ziehUci, gehZu(id), vor(i), zurueck, zumAnfang, zumEnde, zurHauptvariante, befoerdere(id), macheZurHauptvariante(id), loesche(id), setzeKommentar, setzeVorKommentar, setzeNags
- `ZugbaumStand` (unveränderlich): startFen, knoten: Map<Int, Knoten>, aktuellId, tags, wurzel, aktuell, pfad(id), hauptvariante(), istHauptvariante(id), status(id)
- `Pgn.export(Zugbaum | ZugbaumStand | List<Zugbaum>): String`, `Pgn.import(text): List<PgnPartie(baum?, fehler)>`

Paket `de.schachcoach.core.rekonstruktion`
- `Rekonstrukteur.rekonstruiere(bilder: List<Bild(id, platzierung, amZug?)>, Optionen(sortieren, auswahl: Map<Paar, List<uci>>, maxHalbzuege=3, maxKandidaten=40), abbruch: () -> Boolean): Ergebnis` (blockierend, in Dispatchers.Default aufrufen)
- `Ergebnis(stellungen, uebergaenge: Klar | Auswahl(kandidaten, gekuerzt) | Luecke(abgebrochen), abschnitte: List<Zugbaum>, verworfen)`, vollstaendig, partie?, reihenfolge
- **Neu in `Ergebnis`** (alle mit Standardwert; die App muss sie anzeigen): `ignorierteAuswahl: List<Paar>` (Wahl passt zu keinem Kandidaten: neu wählen lassen), `umsortiert` und `wiederholungZusammengefasst` (zur Kontrolle der Reihenfolge auffordern), `zugrechtAngenommen: List<Boolean>` parallel zu `abschnitte` (nach Zugrecht fragen)
- Verhalten geändert: `Pgn.export` nimmt das Brettergebnis vor dem Tag; `Zugbaum` entfernt `Result`, wenn sich das Ende der Hauptvariante ändert; `befoerdere`/`macheZurHauptvariante`/`loesche` ziehen den Vorkommentar in den Kommentar; `Pgn.import` überspringt nur die defekte Variante (Partie hat dann trotzdem `fehler`)
- Manuelle Reihenfolge: Bilder in Wunschreihenfolge übergeben, sortieren=false. Auswahl: uebergang.paar -> kandidat.uci.

## Entscheidungen
- SAN wird selbst aus chesslibs legalen Zügen formatiert, weil das auch das Lesen (PGN) trägt; im Test auf >3000 Zufallszügen identisch mit chesslib MoveList.
- Rochaderechte werden vor jeder Übergabe an chesslib geprüft, weil chesslib sonst still in den Chess960-Modus wechselt.
- Unzureichendes Material ist selbst bestimmt (K, K+Leichtfigur, nur gleichfarbige Läufer), weil chesslib auch KSS-K als Remis wertet.
- SPIEL_BEENDET ist ein FEN-Fehler (laut Architektur); Zugbaum und Rekonstruktion akzeptieren Endstellungen trotzdem, damit man sie laden kann.
- Zugbaum-Speicherformat ist PGN, weil der Rundlauf im Test verlustfrei ist (aktueller Knoten wird nicht gespeichert).
- Kommentare werden einzeilig gespeichert und "}" zu ")", weil PGN dafür kein Escape hat.
- Die Eingabereihenfolge hat Vorrang; sortiert wird nur, wenn sie nicht vollständig ist und das Sortieren weniger offene Übergänge ergibt (Ausnahme: Grundstellung nicht vorn).
- Liefert kein Einzelzug den Übergang, werden 2 und 3 Halbzüge gesammelt, kürzere zuerst.
- Nach einer Lücke gelten wieder alle laut Platzierung möglichen Rochaderechte.
- Sortierung: Ketten aus 1-Halbzug-Kanten mit wechselndem Zugrecht, dann lokale Suche über Gesamtkosten, weil rückgängig machbare Züge sonst falsch herum einsortiert werden.
- Spätere Bilder streichen frühere Kandidaten, die in eine Sackgasse führen; automatisch übernommen wird dennoch nur ein einzelner Halbzug.
- Editor streicht unmöglich gewordene Rechte, fügt aber nie still welche hinzu (rochadeAusGrundstellung() tut das ausdrücklich).

## Bekannte Schwächen
- Muss sortiert werden, werden echte Stellungswiederholungen zu einem Bild zusammengefasst (gekennzeichnet durch `wiederholungZusammengefasst`).
- Eine richtig übergebene Folge mit Lücken bleibt, aber eine verkehrt herum lückenlos legale Eingabe ohne Grundstellung wird als richtig übernommen.
- Nach der Korrektur gemessen (Zufallszüge, 30 % der Bilder fehlen, gemischt, je 10): Reihenfolge richtig bei 40/80/120/160 Halbzügen 10/8/5/7, max. 3,1 s.
- Die Reihenfolge ist bei umkehrbaren Zugfolgen grundsätzlich mehrdeutig. Nach der Korrektur gemessen (Zufallszüge, alle Bilder, gemischt, je 30): 20 und 40 Halbzüge 30/30 exakt, 80 Halbzüge 28/30, max. 1,2 s.
- Die Sortierung wächst polynomiell; über 90 Bilder wurde nicht gemessen (abbrechbar).
- Kein Chess960; NAGs werden nur als Zahlen geführt; ungültige Züge beenden das Lesen der jeweiligen Partie.
- chesslib-Board ist je Abfrage neu; status() mit langem Verlauf kostet O(Verlauf).
- Nicht auf Android ausgeführt, kein Lint. PGN/Regex unter Android ist nur mit ICU 74 des Rechners geprüft; der PGN-/Textquelle-Test in `SelbsttestActivity` (Logcat `SELBSTTEST`) wartet auf Gerät oder Emulator und wurde nicht mit dem Android-SDK übersetzt (nur die beiden neuen Funktionen auf der JVM).

## Tatsächliche Testausgabe
Korrekturrunde: die 10 Befunde wurden zuerst als Tests reproduziert (`Tests run: 50,  Failures: 17`), dann behoben. Neue Tests: `PruefungPgnTest`, `PruefungRekonstruktionTest`.

`OUTDIR=/tmp/bauA tools/offline-test.sh core 'core\.(schach\.|rekonstruktion\.)'`
```
JUnit version 4.13.2
.........Zufallspartie: 86 Bilder, 1117 ms, klar 80/85, Auswahl 5
.....Byrne-Fischer jedes 2.: 578 ms, Klar 0, Auswahl 41, Luecke 0
Byrne-Fischer jedes 3.: 126 ms, Klar 0, Auswahl 27, Luecke 0
....................................
Time: 11.23
OK (50 tests)
```
Laufzeiten sind die `ms`-Werte oben (Desktop). Ganzes core: `OK (132 tests)`.

`python3 -I tools/icu_pruefung.py` (Gegenprobe mit altem `Pgn.kt`: `U_REGEX_RULE_SYNTAX`, Exit 1)
```
OK  core/src/main/kotlin/de/schachcoach/core/engine/UciParser.kt:5
OK  core/src/main/kotlin/de/schachcoach/core/engine/UciParser.kt:9
OK  core/src/main/kotlin/de/schachcoach/core/engine/UciParser.kt:39
OK  core/src/main/kotlin/de/schachcoach/core/engine/intern/Brett.kt:15
OK  core/src/main/kotlin/de/schachcoach/core/feedback/Textquelle.kt:67
OK  core/src/main/kotlin/de/schachcoach/core/schach/Fen.kt:34
OK  core/src/main/kotlin/de/schachcoach/core/schach/Pgn.kt:93
OK  core/src/main/kotlin/de/schachcoach/core/schach/Pgn.kt:121
OK  core/src/main/kotlin/de/schachcoach/core/schach/Stellungsentwurf.kt:110
OK  core/src/main/kotlin/de/schachcoach/core/schach/Stellungsentwurf.kt:135
OK  core/src/main/kotlin/de/schachcoach/core/schach/Zuege.kt:115
OK  core/src/main/kotlin/de/schachcoach/core/schach/Zugbaum.kt:64
OK  core/src/main/kotlin/de/schachcoach/core/schach/Zugbaum.kt:184
ICU 74: 13 Muster, 0 Fehler
```
