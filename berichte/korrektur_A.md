# Korrekturauftrag A (core/schach, core/rekonstruktion)

Grundlage: pruefung_A.md, alle Befunde am Code gegengelesen und plausibel. Alle zehn werden behoben.
Pfade relativ zu `core/src/main/kotlin/de/schachcoach/core/`. Tests in `core/src/test/...`, bestehende nicht abschwächen.
Regexe müssen mit Android-ICU gültig sein: `{` und `}` immer maskieren, auch in Zeichenklassen.
Neue Felder in `Ergebnis` bekommen Standardwerte; im Bericht nennen, damit die App sie anzeigt.

## 1 (blockierend) PGN-Regex: beheben
- `schach/Pgn.kt`, `TOKEN`: `\{([^}]*)}?` wird `\{([^\}]*)\}?`; in der Zug-Klasse `[^\s\{\}();$.*]`; schließende `]` im Tag-Muster als `\]`.
- Gleiche Maskierregel für alle anderen Muster in `core/src/main` (u. a. `feedback/Textquelle.kt` `[^|}]`, `[^}]`).
- Test: neues `tools/icu_pruefung.py` (Vorlage `/tmp/pruefA/icu.py`, mit `python3 -I`), das alle Regex-Literale aus `core/src/main`, `vision/src/main`, `app/src` mit `uregex_open` übersetzt und bei Fehler mit Code != 0 endet. Ausgabe in den Bericht.
- Zusätzlich in `app/src/debug/.../SelbsttestActivity.kt` PGN-Export+Import (mit Kommentar, Variante, FEN-Tag) und einen Textquelle-Platzhalter ausführen und das Ergebnis loggen. Ausführung auf Gerät/Emulator bleibt offen, bis eines da ist; so im Bericht vermerken.

## 2 (wichtig) Kandidatentiefe: beheben
`rekonstruktion/Rekonstrukteur.kt`
- Liefert Tiefe 1 (nach Zugrechtfilter) nichts, Tiefe 2 UND 3 (bis `maxHalbzuege`) sammeln, kürzere zuerst. Liefert Tiefe 1 etwas, bleibt alles wie bisher. Automatisch übernommen wird weiter nur ein einzelner Halbzug.
- Abbruch während der Suche: wie bisher Lücke mit `abgebrochen`.
- Rückwärtsstreichen unverändert; Kürzen auf `maxKandidaten` erst danach.
- `auswahl`, die zu keinem Kandidaten passt: `Ergebnis.ignorierteAuswahl: List<Paar>`.
- Tests: `e4 e5 Bc4 Nf6 Bb5 a6 Ba4 b5` ohne Bild 3 und 4: `Bc4 Nf6 Bb5` ist Kandidat, die Folgeübergänge a6, Ba4, b5 sind `Klar`, nach Bestätigung entsteht die Originalpartie. Falsche Auswahl erscheint in `ignorierteAuswahl`.

## 3 (wichtig) Sortieren: beheben
Bei `sortieren=true`:
1. Zuerst die Eingabereihenfolge rekonstruieren (nur Nachbarn zusammenfassen), ohne `auswahl`. Ist sie vollständig, übernehmen. Ausnahme: Die Grundstellung kommt vor, steht aber nicht an erster Stelle (sonst würde eine rückwärts gewählte Eröffnung als richtig gelten).
2. Sonst sortiert rekonstruieren (ohne `auswahl`) und nur nehmen, wenn (Anzahl Lücken, Anzahl nicht klarer Übergänge) lexikografisch kleiner ist. Bei Gleichstand gilt die Eingabe. In der Ausnahme aus 1 gilt immer die sortierte Folge.
3. `auswahl` erst auf die gewählte Reihenfolge anwenden, damit eine Bestätigung die Reihenfolge nicht kippt.
- `Ergebnis.umsortiert: Boolean` (Reihenfolge weicht von der Eingabe ab) und `Ergebnis.wiederholungZusammengefasst: Boolean` (nicht benachbarte gleiche Bilder vereint).
- Tests: (a) Folge mit Schluss `… Ng5 Rb8 Nf3 Ra8` richtig übergeben: alle Züge inkl. Ra8, nicht umsortiert. (b) Mittelspielfolge `Qf5 Na4 Nb8 Kh1 Nd5` (ruhige Züge, passende Ausgangs-FEN wählen) richtig übergeben: unverändert. (c) Byrne–Fischer jedes 2. und jedes 3. Bild richtig übergeben: keine Lücke, kein falscher `Klar`-Zug. (d) `start, 1.Nf3, 1…Nc6` rückwärts übergeben: richtig sortiert, `umsortiert=true`. (e) bestehende Mischtests bleiben grün; Laufzeiten im Bericht nennen.

## 4 (wichtig) PGN-Ergebnis: beheben
- `Pgn.export`: Liefert das Brett am Ende der Hauptvariante ein Ergebnis (nicht `*`), gilt es. Sonst Tag `Result`, falls `1-0`, `0-1` oder `1/2-1/2`, sonst `*`.
- `Zugbaum`: Ändert sich das Ende der Hauptvariante (ziehen, löschen, befördern), Tag `Result` entfernen. Reine Nebenvarianten lassen ihn stehen.
- Achtung Import: `Leser.baum()` setzt Tags vor den Zügen. `Result` deshalb erst in `abschluss()` setzen.
- Tests: laden, `Qxf7#`, export gibt `1-0`; Mattzug löschen, `d3`: `*`; importierte Aufgabe `1-0` bleibt beim Rundlauf und beim Anlegen einer Nebenvariante, verschwindet beim Verlängern der Hauptvariante.

## 5 (wichtig) Fremd-PGN: beheben
`schach/Pgn.kt`
- Fehler innerhalb einer Variante (Tiefe > 0): Fehler merken, bis zur passenden schließenden Klammer überspringen (Verschachtelung zählen), dann Hauptlinie weiterlesen. Fehler in der Hauptlinie beendet die Partie wie bisher. Das bisherige Kriterium `fehler.isNotEmpty()` braucht dafür einen eigenen Abbruchzustand. Nullzug `--` zählt als solcher Fehler.
- Stillschweigend ignorieren: reine Zahlen, `N`, `=`, `+=`, `=+`, `+/-`, `-/+`, `+-`, `-+`.
- Tagnamen mit `-` zulassen; Tagwert mit unmaskierten Anführungszeichen tolerant lesen (nur als Rückfall, bis Zeilenende); sonst unlesbare `[…]`-Zeile ganz überspringen.
- Kommentar vor dem ersten Tag/Zug erzeugt keine eigene Partie, sondern wird Wurzelkommentar der folgenden.
- Test: je ein Fall pro Zeile der Tabelle in pruefung_A.md, dazu zwei Partien in einer Datei.

## 6 (klein) Rochaderechte nach Lücke: beheben
- Nach einem Übergang ohne Kandidaten `moeglicheZustaende(naechste)` ohne Einschränkung auf frühere Rechte. Unkritisch, weil Rochade nur vorgeschlagen wird, wenn die Bilder sie zeigen.
- Test: Opernpartie mit a1 als Dame in Bild 10: 22>23 ist `Klar` (O-O-O).

## 7 (klein) Unvollständige FEN: beheben
- `schach/Zugbaum.kt`, Zweig SPIEL_BEENDET: normierte FEN mit 6 Feldern aus `Stellungsentwurf.vonFen(...)!!.toFen(halbzuege, zugnummer)`, Zähler aus der Eingabe, sonst 0 und 1.
- Test: `7k/5Q2/6K1/8/8/8/8/8 b`, auch mit führenden Leerzeichen.

## 8 (klein) Vorkommentar: beheben
- Wird ein Knoten erstes Kind (`befoerdere`, `macheZurHauptvariante`, `loesche` des bisherigen ersten Kinds), `vorKommentar` vorn an `kommentar` anhängen und leeren.
- Test: Beispiel aus dem Bericht, Rundlauf nach Befördern identisch; ebenso nach Löschen.

## 9 (klein) NAG-Liste: beheben
- `setzeNags`: `nags.toList()`. Test wie im Bericht.

## 10 (klein) Angenommenes Zugrecht: beheben
- `Ergebnis.zugrechtAngenommen: List<Boolean>`, parallel zu `abschnitte`: true, wenn der Abschnitt keine Züge hat, das Zugrecht unbekannt ist und die möglichen Startzustände beide Farben enthalten.
- Tests: Einzelbild `4k3/8/8/3pP3/8/8/8/R3K3` true; Grundstellung, Bild mit `amZug`, Abschnitt mit Zug: false.
