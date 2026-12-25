# Prüfung A: core/schach und core/rekonstruktion

Geprüft am Stand des Arbeitsverzeichnisses vom 25.12.2026 (kein Commit für `core/` vorhanden). Kopie und Gegenproben: `/tmp/pruefA/baum`, `/tmp/pruefA/icu.py`, Ausgaben `/tmp/pruefA/l1.txt` bis `l4.txt`. Quellcode nicht verändert. Alles lief auf der Desktop-JVM, nichts auf Android.
Pfade relativ zu `core/src/main/kotlin/de/schachcoach/core/`. Kein Befund davon ist behoben.

| Nr. | Schwere | Kurz |
|---|---|---|
| 1 | **blockierend** | PGN-Regex ist auf Android ungültig: Speichern, Laden und Export stürzen ab |
| 2 | **wichtig** | Lücke von 3 Halbzügen: richtiger Kandidat fehlt manchmal, danach kippen alle folgenden Übergänge |
| 3 | **wichtig** | Automatisches Sortieren zerstört richtige Reihenfolgen und meldet „vollständig" |
| 4 | **wichtig** | PGN-Ergebnis veraltet: Partie nach Laden weitergespielt, Matt, trotzdem `*` |
| 5 | wichtig | Fremd-PGN: ein Fehler in einer Nebenvariante verwirft den Rest der Hauptpartie |
| 6 | klein | Ein falsch erkanntes Bild löscht Rochaderechte, spätere Rochade wird zur Lücke |
| 7 | klein | Unvollständige FEN einer beendeten Stellung wird nicht normiert |
| 8 | klein | Vorkommentar wandert nach dem Befördern beim Speichern zum vorigen Zug |
| 9 | klein | `setzeNags` übernimmt die Liste des Aufrufers, Schnappschuss ist nachträglich änderbar |
| 10 | klein | Einzelbild: angenommenes Zugrecht „Weiß" ist im Ergebnis nicht erkennbar |

## Befunde

### 1. blockierend: PGN-Regex kompiliert auf Android nicht
**Ort:** `schach/Pgn.kt:94`, Teil `|\{([^}]*)}?`. Die schließende Klammer `}` außerhalb einer Zeichenklasse ist nicht maskiert.
**Ursache:** Android nutzt für `java.util.regex` die ICU-Bibliothek. Sie lehnt das ab, die Desktop-JVM nicht. Deshalb sind alle Offline-Tests grün.
**Reproduktion:** `python3 -I /tmp/pruefA/icu.py` übergibt die Muster an die ICU 74 des Systems (`uregex_open`):
```
TOKEN gesamt U_REGEX_RULE_SYNTAX offset 63 | Kontext: '\\{([^}]*)}?|'
TOKEN mit \} U_ZERO_ERROR
```
Dasselbe Verhalten ist für Android beschrieben (StackOverflow 45074813, `PatternSyntaxException` bei unmaskiertem `}`). Auf einem Gerät habe ich es nicht ausgeführt.
**Folge:** `TOKEN` ist ein Feld von `object Pgn`. Schon der erste Zugriff scheitert (`ExceptionInInitializerError`), also auch `Pgn.export`. PGN ist zugleich das Speicherformat, betroffen sind damit Teil B Punkt 2, 7 und 11.
**Vorschlag:** `\}?` statt `}?` (kompiliert mit ICU). Danach Export und Import einmal als Instrumented Test oder im Emulator ausführen. Die übrigen Regexe in `core/src/main` (Zuege, Stellungsentwurf, Zugbaum, UciParser, Textquelle, Brett) habe ich mit ICU geprüft: alle gültig.

### 2. wichtig: Kandidatensuche hört bei der kleinsten Tiefe auf
**Ort:** `rekonstruktion/Rekonstrukteur.kt:47`, Schleife `while (gefunden.isEmpty() && tiefe <= maxHalbzuege …)`.
**Ursache:** Zwei und drei Halbzüge können dieselbe Platzierung ergeben, wenn eine Figur in zwei Schritten statt in einem zieht. Gesucht wird nur bis zur ersten Tiefe mit Treffern. Das falsche Zugrecht wird dann weitergetragen.
**Reproduktion:** Partie `e4 e5 Bc4 Nf6 Bb5 a6 Ba4 b5`, Bilder 3 und 4 fehlen:
```
2>5:?1[[Bb5, Nf6]]  5>6:?17[[Na3, a6, Nb1], …]  6>7:?14[[Ng4, Ba4, Nf6], …]  7>8:?12[[Na3, b5, Nb1], …]
```
- `Bc4 Nf6 Bb5` wird nie angeboten. Gibt man es als `auswahl` vor, wird es still ignoriert.
- Alle folgenden Übergänge sind einzelne legale Züge (`a6`, `Ba4`, `b5`), erscheinen aber als Auswahl mit unsinnigen Umwegen. Die Partie lässt sich nur retten, indem man ein Bild ergänzt.
- Häufigkeit in Zufallspartien mit bekanntem Zustand: 5 von 280 Dreierlücken.

**Erwartet:** Alle Kandidaten bis drei Halbzüge (Teil A §4), und Einzelzüge nach der Lücke werden automatisch übernommen.
**Vorschlag:** Wenn Tiefe 1 nichts liefert, Tiefe 2 **und** 3 sammeln. Danach wie bisher rückwärts streichen, dabei Zustände bevorzugen, von denen aus der nächste Übergang mit einem Zug gelingt. Eine nicht passende `auswahl` melden statt ignorieren.

### 3. wichtig: Sortieren verschlechtert richtige Reihenfolgen, ohne Hinweis
**Ort:** `rekonstruktion/Rekonstrukteur.kt:34-35`, `:116` (`zusammenfassen` über alle Bilder), `rekonstruktion/Sortierung.kt:157` (`verbessere`). Die Eingabereihenfolge fließt nicht in die Kosten ein.

**a) Wiederholte Stellung: Züge fehlen, trotzdem `vollstaendig = true`.** Partie mit Schluss `… Ng5 Rb8 Nf3 Ra8`, Bilder in richtiger Reihenfolge:
```
auto:    vollst=true  … 15>16:[Rb8] 16>17:[Nf3]          (Ra8 fehlt im PGN)
manuell: vollst=true  … 16>17:[Nf3] 17>18:[Ra8]
```
Der Bericht nennt das Zusammenfassen als Schwäche, nicht aber, dass das unvollständige PGN als vollständig gilt.

**b) Partie rückwärts.** Fünf ruhige Figurenzüge ab einer Mittelspielstellung, richtig sortiert übergeben: in 4 von 60 Folgen umgestellt, alle 4 mit `vollst=true`. Beispiel, gespielt `Qf5 Na4 Nb8 Kh1 Nd5`:
```
reihenfolge=[5, 4, 3, 2, 1, 0]   Nf6 Kg1 Nc6 Nc3 Qd5
```

**c) Folgen mit Lücken.** Byrne–Fischer (82 Halbzüge), richtig sortiert übergeben:

| Bilder | Übergänge ohne Sortieren | Übergänge mit Sortieren |
|---|---|---|
| jedes 2. | 41 Auswahl, 0 Lücken | 39 Auswahl, 2 Lücken |
| jedes 3. | 27 Auswahl, 0 Lücken | 20 Auswahl, 4 Lücken, **3 falsche Züge als „klar"** |

**Erwartet:** Eine Eingabe, die schon eine lückenlose legale Folge bildet, bleibt unverändert.
**Vorschlag:** Zuerst die gegebene Reihenfolge prüfen (nur Nachbarn zusammenfassen). Ist sie ganz klar, übernehmen. Sonst sortieren und das Ergebnis nur nehmen, wenn es weniger offene Übergänge hat. Wurde umsortiert oder eine nicht benachbarte Wiederholung zusammengefasst, das im `Ergebnis` kennzeichnen, damit die Oberfläche zur Kontrolle auffordert.

### 4. wichtig: Ergebnis bleibt nach dem Laden stehen
**Ort:** `schach/Pgn.kt:17`. Der Tag `Result` hat Vorrang vor dem Brett. Der Export schreibt ihn immer, der Import übernimmt ihn.
**Reproduktion:** Partie nach `… Nf6` exportieren, importieren, `Qxf7#` ziehen, exportieren:
```
[Result "*"]
1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7# *
```
Ohne Speichern dazwischen kommt richtig `1-0`. Umgekehrt bleibt nach Löschen des Mattzugs und `d3` ein `1-0` stehen: `4. d3 1-0`.
**Erwartet:** `1-0` bei Matt, `*` bei offener Stellung.
**Vorschlag:** Endet die Hauptvariante mit Matt, Patt oder Remis, gilt das Brett. `*` nie als festen Tag behandeln. Ein `1-0`/`0-1` ohne Brettende (Aufgabe) löschen, sobald die Hauptvariante geändert wird.

### 5. wichtig: Fremd-PGN bricht zu früh ab
**Ort:** `schach/Pgn.kt:189-201`, nach einem Fehler werden alle weiteren Token der Partie übergangen. Der Bericht nennt das Verhalten; die Folge für die Hauptpartie ist aber groß. Für selbst erzeugte PGN ohne Belang, nur für den Import fremder Dateien.

| Eingabe | Gelesen |
|---|---|
| `1. e4 e5 (1... -- 2. d4) 2. Nf3 Nc6 3. Bb5 a6 *` (Nullzug, bei kommentierten Partien üblich) | nur `e4 e5` |
| `1 e4 e5 2 Nf3 *` (Zugnummer ohne Punkt, laut PGN-Norm beim Import erlaubt) | nichts |
| `1. e4 e5 2. Nf3 N Nc6 *`, `1... e5 = 2. Nf3` (Neuerungs- und Bewertungszeichen) | bis zum Zeichen |
| `[White-Elo "2000"]` oder Tagwert mit unmaskierten Anführungszeichen | leere Zusatzpartie mit Fehler, Tag verloren |
| Kommentar vor dem ersten Tag | leere Zusatzpartie ohne Fehler |

**Vorschlag:** Bei einem Fehler in einer Variante nur bis zu deren schließender Klammer überspringen und den Fehler merken. Reine Zahlen, `N`, `=`, `+=`, `+/-` und Ähnliches ignorieren. Unlesbare `[…]`-Zeilen als Ganzes überspringen.

### 6. klein: Falsches Bild vergiftet Rochaderechte
**Ort:** `rekonstruktion/Rekonstrukteur.kt:68`. Nach einer Lücke gelten nur Rechte, die auch das Bild davor zuließ.
**Reproduktion:** Opernpartie, in Bild 10 ist a1 als Dame statt Turm erkannt. Neben den erwarteten Lücken 9>10 und 10>11 entsteht `22>23:LUECKE`, obwohl zwischen beiden Bildern genau ein legaler Zug liegt (`O-O-O`). Nach Korrektur von Bild 10 verschwindet sie.
**Vorschlag:** Nach einem Übergang ohne Kandidaten alle laut Platzierung möglichen Rechte zulassen oder das Recht erst beim zweiten Bild in Folge streichen.

### 7. klein: Beendete Stellung mit unvollständiger FEN
**Ort:** `schach/Zugbaum.kt:64`, der Rohtext wird übernommen statt der normierten FEN.
**Reproduktion:** `Zugbaum("7k/5Q2/6K1/8/8/8/8/8 b")` exportiert `[FEN "7k/5Q2/6K1/8/8/8/8/8 b"]`, also ohne die Pflichtfelder. Mit zwei führenden Leerzeichen: `IllegalArgumentException: No enum constant com.github.bhlangonijr.chesslib.Square.B`.
**Vorschlag:** `Stellungsentwurf.vonFen(startFen)!!.toFen(…)` mit den gelesenen Zählern verwenden.

### 8. klein: Vorkommentar nach Befördern nicht verlustfrei
**Ort:** `schach/Pgn.kt:79` zusammen mit `Zugbaum.befoerdere`.
**Reproduktion:** `1. e4 {gut} e5 ({Sizilianisch} 1... c5 2. Nf3) 2. d4 *`, `c5` befördern, speichern, laden:
```
vorher  e4{gut} -> c5<Sizilianisch>
nachher e4{gut Sizilianisch} -> c5
```
Der Text bleibt erhalten, hängt aber am falschen Zug.
**Vorschlag:** Beim Befördern den Vorkommentar in den Kommentar des Zugs übernehmen.

### 9. klein: Schnappschuss über NAG-Liste veränderbar
**Ort:** `schach/Zugbaum.kt:154`.
**Reproduktion:** `val l = mutableListOf(1); b.setzeNags(1, l); val s = b.stand; l += 4` ergibt `s.aktuell.nags == [1, 4]`.
**Vorschlag:** `nags.toList()`.

### 10. klein: Angenommenes Zugrecht ist unsichtbar
**Ort:** `rekonstruktion/Rekonstrukteur.kt:130`, `einzel()`.
**Reproduktion:** Ein einzelnes Bild `4k3/8/8/3pP3/8/8/8/R3K3` ohne Zugrecht liefert `vollst=true` und Start-FEN `… w Q - 0 1`. Dass Weiß nur angenommen ist, steht nirgends. Dasselbe gilt für Bilder zwischen zwei Lücken.
**Vorschlag:** Im `Ergebnis` kennzeichnen, damit die App nachfragt (Teil B Punkt 1).

## Geprüft und in Ordnung

**Regeln und FEN**
- Pseudolegale Züge plus `doMove` (Suche und Sortierung) gegen `generateLegalMoves`: 15.741 Stellungen, 0 Abweichungen. `undoMove` stellt die FEN immer wieder her, und `FenPruefer` gibt alle diese FENs unverändert zurück.
- Dreifache Wiederholung mit nicht nutzbarem en-passant-Feld wird richtig erkannt.

**Zugbaum und PGN (Desktop-JVM)**
- Rundlauf eines Baums mit 500 Knoten samt Verschachtelung verlustfrei, 276 ms.
- Fremd-PGN mit CRLF, Kommentaren über Zeilen, `%clk`, `;`, NAGs, mehrfach geschachtelten Varianten, `e.p.`, `++`, `a8Q`, Ergebnis in einer Variante und Zeilenumbruch in der Zugnummer.
- Alte Schnappschüsse bleiben bei Ziehen, Löschen und Befördern unverändert (Ausnahme Befund 9). `Zugbaum` ist wie dokumentiert nicht thread-sicher: Alle Änderungen, auch NAGs und Kommentare aus der Auswertung, müssen in der App auf demselben Thread laufen.

**Rekonstruktion**
- en passant aus der Bildfolge für Weiß und Schwarz, auch als allererster Übergang und mit fehlendem Bild davor.
- Unterverwandlung (`a8=N`, `bxa1=R+`).
- Nach `Rg1`/`Rh1` ist das kurze Rochaderecht weg, das lange bleibt. Rochade danach wird abgelehnt.
- Beginn im Mittelspiel mit Schwarz am Zug (Byrne–Fischer ab Halbzug 21, 31, 47, 63) vollständig und mit richtigem Zugrecht.
- Ein Bild, identische Bilder, Mattbild, unlesbares Bild, Bild ohne König.
- Ein falsch erkanntes Feld erzeugt Lücken genau um das betroffene Bild, die Reihenfolge bleibt richtig (Ausnahme Befund 6).
- Mehrere Lücken nacheinander bestätigen ergibt die Originalpartie.
- Höchstens 10 Kandidaten bei 600 zufälligen Dreierlücken, die Grenze von 40 wurde nie erreicht.
- Gemischte vollständige Partien (33, 45, 82 Halbzüge): je 10 von 10 exakt. Mit 30 % fehlenden Bildern: 10, 9 und 5 von 10.
- Laufzeit gemischt: 120 Halbzüge 1,6 s, 160 Halbzüge 3,8 s (Desktop, 2 Kerne, unter Last).

**Testabdeckung nach §7**
- In diesem Teil vorhanden: Rochade, en passant, Umwandlung, Schach, Matt, Patt, ungültige FEN, Bildfolge vollständig, vertauscht, mit Lücke und mit mehreren möglichen Zügen. Abgeschwächte oder übersprungene Tests habe ich nicht gefunden.
- Es fehlen Tests für die Befunde 1 bis 4.
