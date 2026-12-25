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
- Manuelle Reihenfolge: Bilder in Wunschreihenfolge übergeben, sortieren=false. Auswahl: uebergang.paar -> kandidat.uci.

## Entscheidungen
- SAN wird selbst aus chesslibs legalen Zügen formatiert, weil das auch das Lesen (PGN) trägt; im Test auf >3000 Zufallszügen identisch mit chesslib MoveList.
- Rochaderechte werden vor jeder Übergabe an chesslib geprüft, weil chesslib sonst still in den Chess960-Modus wechselt.
- Unzureichendes Material ist selbst bestimmt (K, K+Leichtfigur, nur gleichfarbige Läufer), weil chesslib auch KSS-K als Remis wertet.
- SPIEL_BEENDET ist ein FEN-Fehler (laut Architektur); Zugbaum und Rekonstruktion akzeptieren Endstellungen trotzdem, damit man sie laden kann.
- Zugbaum-Speicherformat ist PGN, weil der Rundlauf im Test verlustfrei ist (aktueller Knoten wird nicht gespeichert).
- Kommentare werden einzeilig gespeichert und "}" zu ")", weil PGN dafür kein Escape hat.
- Sortierung: Ketten aus 1-Halbzug-Kanten mit wechselndem Zugrecht, dann lokale Suche über Gesamtkosten, weil rückgängig machbare Züge sonst falsch herum einsortiert werden.
- Spätere Bilder streichen frühere Kandidaten, die in eine Sackgasse führen; automatisch übernommen wird dennoch nur ein einzelner Halbzug.
- Editor streicht unmöglich gewordene Rechte, fügt aber nie still welche hinzu (rochadeAusGrundstellung() tut das ausdrücklich).

## Bekannte Schwächen
- Echte Stellungswiederholungen werden beim automatischen Sortieren zu einem Bild zusammengefasst (bei sortieren=false nur direkte Nachbarn).
- Die Reihenfolge ist bei umkehrbaren Zugfolgen grundsätzlich mehrdeutig. Messung (Zufallszüge, alle Bilder, gemischt, je 30 Partien): 20 und 40 Halbzüge 30/30 exakt, 80 Halbzüge 28/30, max. ca. 1 s.
- Die Sortierung wächst polynomiell; über 90 Bilder wurde nicht gemessen (abbrechbar).
- Kein Chess960; NAGs werden nur als Zahlen geführt; ungültige Züge beenden das Lesen der jeweiligen Partie.
- chesslib-Board ist je Abfrage neu; status() mit langem Verlauf kostet O(Verlauf).
- Nicht auf Android ausgeführt, kein Lint.

## Tatsächliche Testausgabe
`OUTDIR=/tmp/bauA tools/offline-test.sh core 'core\.(schach\.|rekonstruktion\.)'`
```
JUnit version 4.13.2
.........Zufallspartie: 86 Bilder, 2164 ms, klar 80/85, Auswahl 5
.......................
Time: 13.29
OK (32 tests)
```
Der Filter `schach|rekonstruktion` trifft wegen `de.schachcoach` auch B's Tests; dieser Gesamtlauf von core ergab zuletzt `OK (111 tests)`.
