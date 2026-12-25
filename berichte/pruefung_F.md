# Prüfung F: Bildeingabe, mehrere Bilder, Auswertung, Sprache, Einlernen; Stichprobe E

Geprüfter Stand: Kopie vom 25.12.2026, 22:41 Uhr, in `/tmp/pruefF`. `EckenAnsicht.kt` und `Erkennungsdienst.kt` wurden danach geändert (V-Korrekturen) und sind im neuen Stand **nicht** geprüft. Alle anderen Dateien unter `app/src/main` waren um 23:10 Uhr unverändert. Pfade ab `app/src/main/kotlin/de/schachcoach/`.

**Ausgeführt:** Code gelesen; 29 eigene Gegenproben (`PruefungFTest.kt`, `PruefungF2Test.kt` in `/tmp/pruefF/app/src/test/...`, Ausgaben in `/tmp/pruefF_ergebnis.txt`, Kürzel T/U/S/R/E01). R01 und R02 liefen mit echtem Stockfish 19 (x86) auf dem Rechner. Dazu grün: `KorrekturE*` (26), `BildTest` (13), `MehrbildTest` (9), `AuswertungTest` (6), `EinlernenTest` (2), `Sprache*` (2). Alle 80 Bilder `f_*` mit Stand 22:33 Uhr angesehen.
**Nicht ausgeführt:** Gerät, Emulator, echte Kamera, Photo Picker, echtes Teilen-Menü, echtes Prozessende, LiteRT/OpenCV auf Android, TalkBack, `BildOberflaechenTest`, Lint.

Ergebnis: 0 blockierend, 9 wichtig, 14 klein.

## Wichtig

**F1. Auswertung längerer Partien wird kaum fertig, weil jede Unterbrechung bei Zug 0 beginnt**
- `auswertung/AuswertungViewModel.kt:106-156`. `keepScreenOn`/`FLAG_KEEP_SCREEN_ON` kommt in der App nicht vor.
- Beleg R01 (echte Engine, Standard 1,5 s): bis Zug 6 von 10 waren es 12,2 s und 8 Suchen. Nach kurzem Hintergrund steht die Anzeige auf 0 von 10, es folgen 11 weitere Suchen.
- Folge (gerechnet, nicht am Gerät gesehen): 40 Züge brauchen mindestens 81 × 1,5 s ≈ 2 Minuten. Schaltet sich der Bildschirm vorher ab, kommt `ON_STOP`, und alles beginnt neu.
- Erwartung: A §7, Hintergrund ohne Datenverlust; B 7. F.md nennt nur den Neubeginn, nicht die Folge mit dem Bildschirm.
- Vorschlag: Bildschirm während `Laeuft` anlassen und fertige Suchergebnisse im ViewModel behalten.

**F2. Zwei Bildschirme teilen sich einen Bildordner; Teilen bei laufender App zerstört den älteren**
- `bild/BildViewModel.kt` (`Sitzung("einzel")`, `raeumeAuf` in `nimm`), `mehrbild/MehrbildViewModel.kt:66,95`, `ui/Navigation.kt:58-59` (`launchSingleTop` greift nur, wenn das Ziel oben liegt)
- Beleg U01: Bild → Analyse → neues Bild geteilt ergibt den Stapel `start, bild, analyse, bild`. Zurück im ersten Bild fehlt die Datei; „Foto“ endet mit „Die Erkennung ist nicht gelaufen“.
- Beleg T03: eine Änderung im alten Bildschirm überschreibt den Stand des neuen, ein Neustart lädt danach gar kein Bild. T03b: bei Mehrbild ebenso, 3 Einträge ohne Dateien, nach Neustart 0 Bilder.
- Verschärfend (abgeleitet): `launchMode="singleTop"` (`AndroidManifest.xml:26`) nutzt eine laufende Activity nur im selben Task. Teilt die Galerie in ihrem eigenen Task, entsteht eine zweite `MainActivity` mit eigenen ViewModels. `onNewIntent` kommt dann nicht. Am Gerät prüfen.
- Dazu: geteilte Bilder ersetzen eine angefangene Partie ohne Rückfrage (`MehrbildScreen.kt:102`), der Knopf „Neue Partie“ fragt dagegen. F.md nennt das als Schwäche.
- Vorschlag: beim Teilen auf ein vorhandenes `bild`/`mehrbild` zurückgehen (`popUpTo`), `singleTask` prüfen, vor dem Ersetzen fragen.

**F3. Neu durch die Korrektur E1: nie gespielte Engine-Züge werden zur Partie und werden ausgewertet**
- `ui/analyse/AnalyseViewModel.kt:253-268`
- Beleg E01: ohne Engine-Gegner e4 e5 gespielt, „Matt zeigen“ (kein Matt, beste Fortsetzung), pausiert, dann Sf3 Sc6 gezogen. PGN: `1. e4 e5 2. Bc4 ( 2. Nf3 2... Nc6 ) 2... Nf6 3. d3 Bc5 4. c3 O-O`. Ausgewertet werden `e4 e5 Bc4 Nf6 d3 Bc5 c3 O-O`, also sechs Züge, die niemand gespielt hat. Sf3 und Sc6 fehlen.
- Dasselbe gilt laut Code für „Ab hier selbst ziehen“ und „Hinweis“ aus der Matt-Ansicht. Kennzahlen und Fortschritt werden dadurch falsch.
- Vorschlag: gezeigte Folge als Nebenvariante einfügen, wenn vorher schon Züge gespielt wurden, oder den eigenen Zug zur Hauptvariante machen und die Folge daneben behalten.

**F4. Zwei Analysen derselben Partie überschreiben sich**
- `auswertung/AuswertungViewModel.kt:162`, `AuswertungScreen.kt` (`springe`), `ui/Navigation.kt:60-63`
- Beleg T17: Analyse → Auswertung → „Stellung ansehen“ öffnet eine zweite Analyse. Dort die Variante 1…d5 gespielt, gespeichert ist `1. f3 e5 ( 1... d5 ) …`. Zurück in der ersten Analyse genügt ein Tipp auf „Anfang“, und die Variante ist aus der Datenbank verschwunden.
- Beleg U02: Doppeltipp auf einen Zug öffnet zwei Analysen (`start, auswertung, analyse, analyse`). E14 schützt nur `analyseFen`/`analysePgn`.
- Vorschlag: zur vorhandenen Analyse zurückgehen statt eine neue zu öffnen; beim Sichtbarwerden neu laden; Doppeltipp für alle Ziele sperren.

**F5. Rochaderecht fehlt nach einer Figurenkorrektur**
- `bild/BildEintrag.kt:56`; `Stellungsentwurf` streicht Rechte, ergänzt aber keine
- Beleg T04: Dame statt König auf e1 erkannt, König gesetzt. Ergebnis `… RNBQKBNR w kq`, Weiß darf nicht rochieren.
- Erwartung: A §4 „Rochade annehmen, wenn König und Turm auf ihren Ausgangsfeldern stehen“. Die Kästchen stehen unterhalb der Palette und werden leicht übersehen.
- Vorschlag: in `mitEntwurf` neu mögliche Rechte ergänzen, außer der Nutzer hat sie abgewählt.

**F6. Umschalten „Screenshot/Foto“ löscht alle Korrekturen ohne Rückfrage**
- `bild/BildViewModel.kt:116`, `mehrbild/MehrbildViewModel.kt:227`
- Beleg T01: gedreht und Bauer entfernt, dann Foto und wieder Screenshot. Beides ist weg, auch das Zurückschalten hilft nicht. F.md nennt den Verlust nur für neue Ecken.
- Vorschlag: bei vorhandenen Korrekturen fragen oder das Ergebnis je Art merken.

**F7. Dieselbe Partie wird doppelt gespeichert und zählt doppelt im Fortschritt**
- `mehrbild/MehrbildViewModel.kt:243,261` (`partieId = null` bei jeder Änderung), `daten/PartienRepository.kt:118`
- Beleg T14: gespeichert, dann nur ein unsicheres Feld bestätigt. „Partie speichern“ erscheint wieder und legt einen zweiten Datensatz mit gleichem PGN an. Die erste Fassung gilt für die zweite als „frühere Partie“.
- Vorschlag: `partieId` behalten und den Datensatz aktualisieren; nur zurücksetzen, wenn sich das PGN ändert; gleiche Zugfolgen im Fortschritt einmal zählen.

**F8. Hinweis „Eine frühere Zugwahl passt nicht mehr. Bitte wähle neu.“ bleibt für immer stehen**
- `mehrbild/MehrbildViewModel.kt:166,179` (`auswahl` wird nie bereinigt), Anzeige `MehrbildScreen.kt:237`
- Beleg T09: Zugfolge gewählt, danach die fehlenden Bilder ergänzt. Alle Übergänge sind klar, die Partie ist fertig, der Hinweis steht trotzdem da, auch nach Neustart. Es gibt nichts zu wählen.
- Beleg T10: Bild-IDs werden wiederverwendet (Zeile 98). Letztes Bild entfernt, neues hinzugefügt: Die alte Wahl `Nf3 e5 e4` gilt ohne neue Bestätigung.
- Vorschlag: Wahlen entfernen, deren Paar nicht mehr benachbart ist; IDs nie wiederverwenden.

**F9. Von Hand eingerichtetes, noch nicht gelesenes Bild wird überschrieben**
- `mehrbild/MehrbildViewModel.kt:210`
- Beleg T11: Lesen abgebrochen, Bild 1 über „Korrigieren“ gesetzt. Es bleibt `OFFEN`, zählt nicht und sperrt das Speichern. „Weiter lesen“ ersetzt die Handarbeit durch die Erkennung.
- Vorschlag: nach einer Änderung von Hand auch `OFFEN` auf `FERTIG` setzen.

## Klein

**F10. Alte Auswertung nach geänderter Partie.** `AuswertungViewModel.kt:54,147`. T18: Partie bei offenem Auswertungsbildschirm geändert, nach der Rückkehr stehen dort weiter die alten Züge. Neu geöffnet stimmt es (vorhandener Test).

**F11. Spätere Partien gelten als frühere.** `daten/Datenbank.kt:71` ohne Zeitgrenze. T15: älteste Partie mit anderer Farbe neu ausgewertet, verglichen wird mit der danach gespielten („1 frühere Partie“).

**F12. Absturz beim Öffnen nach Umbenennung einer Meldung.** `BildEintrag.kt:128,132`; `Sitzung.lade` fängt nur JSON-Fehler. T08: unbekannter Name im Stand ergibt `IllegalArgumentException` im Konstruktor, bei Bild und Mehrbild, bei jedem Öffnen. Vorsicht bei Änderungen an `Meldung`. Vorschlag: nicht lesbaren Stand verwerfen.

**F13. Sackgasse nach unlesbarem Bild.** `BildViewModel.kt:62`. T06: während der Erkennung ein kaputtes Bild geteilt. Das alte bleibt `OFFEN`; selbst mit vollständiger Stellung und Zugrecht ist „Analysieren“ gesperrt, ohne Grund.

**F14. Abbruch beim Umschalten.** T02: „Foto“ ist markiert, die Stellung stammt vom Screenshot-Modell, erneutes Tippen tut nichts.

**F15. Regelverstoß vor der Zugwahl.** `KorrekturAnsicht.kt:150-155`. T05: Steht Schwarz im Schach und ist noch kein Zugrecht gewählt, erscheint „Die Seite, die nicht am Zug ist, steht im Schach. Prüfe das Zugrecht.“ statt „Wähle, wer am Zug ist“. Intern gilt schon Weiß, obwohl niemand gewählt hat. Mit Schwarz ist die Stellung gültig.

**F16. Bilder über 100 fallen still weg.** `MehrbildViewModel.kt:102`. T12: 103 übergeben, 100 übernommen, kein Hinweis.

**F17. Datum folgt der Gerätesprache.** `MehrbildScreen.kt:503`. S01: deutsche App auf englischem Gerät speichert „Partie aus Bildern, Dec 25, 2026“. Rest von E22.

**F18. Nach einmaligem Verschieben wird nie wieder sortiert.** `MehrbildViewModel.kt:160`. T29: hin- und zurückgeschoben, fehlendes Bild über „Bilder hinzufügen“ ergänzt, es bleibt am Ende und die Partie unfertig. Ohne Verschieben wird es richtig einsortiert. Vorschlag: Knopf „Automatisch sortieren“.

**F19. „Entfernen“ löscht alle gleichen Bilder.** `MehrbildScreen.kt:373`. T30: Karte mit zwei gleichen Bildern, danach fehlt die Stellung ganz. Zu Unrecht zusammengefasste Stellungen lassen sich nicht trennen, obwohl der Hinweis zum Prüfen auffordert.

**F20. Querformat, „Zug wählen“.** `f_quer_6_zugwahl.png`: Die Auswahlchips liegen unterhalb des sichtbaren Bereichs, „Übernehmen“ ist aktiv. Man bestätigt leicht den ersten Vorschlag, ohne die anderen zu sehen.

**F21. „Bild analysieren“ öffnet immer das letzte Bild.** `BildViewModel.kt:55`. U03: keine Quellwahl mehr, nur die zwei Symbole oben. Ohne Hinweis verwirrend.

**F22. Fremder Anbieter kann die App beenden.** `Bildspeicher.kt` fängt `IOException`, `SecurityException`, `IllegalArgumentException`, `OutOfMemoryError`. T07: eine `IllegalStateException` des Anbieters geht durch. Vorschlag: `RuntimeException` fangen.

**F23. Einlernen.** T24: zweimal dasselbe Bild wird für beide Seiten angenommen (mit Attrappe; der Code vergleicht die Lage nicht). Nach dem Einlernen wird das offene Bild nicht neu gelesen, und „Foto“ antippen löst nichts aus (gelesen). Annahme falscher Stellungen ist V2, hier nicht bewertet.

## Auftragspunkte

| Punkt | Stand | Bemerkung |
|---|---|---|
| A §4 Ausrichtung, Knopf zum Drehen | erfüllt | Güte der Erkennung siehe V5 |
| A §4 Rochade annehmen, sichtbar, änderbar | teilweise | F5 |
| A §4 unsichere Felder markiert, Regelverstoß zurück | erfüllt | F15 |
| A §4 nur ein legaler Zug automatisch | erfüllt | Ausnahme alte Wahl, F8 |
| A §4 bis drei Halbzüge, Kandidaten, Bestätigung, sonst Lücke | erfüllt | F20 |
| A §4 Doppelte zusammenfassen, `SetUp`/`FEN` | erfüllt | F19; Tags kommen aus `core`, hier nicht neu geprüft |
| A §4 Farbe einmal fragen, Fortschritt aus eigenen Zügen | teilweise | F7, F11 |
| A §4 ohne frühere Partien kein Vergleich, Texte duzen | erfüllt | |
| A §5 Erkennung lokal, austauschbar | erfüllt | |
| A §5 Trefferquoten | nicht geprüft | siehe pruefung_V |
| A §5 „Mein Brett einlernen“ | teilweise | F23, V2; auf keinem Android gelaufen |
| A §5 Beispielbilder des Nutzers | fehlt | `beispiele/` nicht vorhanden, Quote für echte Bilder unbekannt |
| A §7 Tests: Bildfolge vollständig, vertauscht, Lücke, mehrdeutig | erfüllt | `MehrbildTest` |
| A §7 Drehen, Hintergrund, Abbruch ohne Verlust | teilweise | F1, F2, F4, F9 |
| A §7 Funktionen auf Gerät/Emulator | offen | nicht Teil dieser Prüfung |
| B 1 Galerie, Kamera, Teilen | teilweise | Ablauf mit Attrappen in Ordnung; F2 |
| B 1 Korrigieren, Zugrecht-Pflicht, klare Meldung | teilweise | Pflicht greift; F5, F6, F13 |
| B 2 sortieren, Reihenfolge ändern | teilweise | F18 |
| B 2 Züge rekonstruieren, Lücken, wählen/ergänzen | teilweise | F8, F9 |
| B 2 PGN speichern und exportieren | teilweise | F7; nur lückenlose Partien, dokumentiert |
| B 7 Übersicht, Genauigkeit, Wendepunkte, Teilen | erfüllt | |
| B 7 Stärken, höchstens drei Schwerpunkte mit Übung | erfüllt | |
| B 7 Fortschritt | teilweise | F7, F11 |
| B 7 Auswertung ganzer Partien | teilweise | F1, F3 |
| Sprache Deutsch, Englisch wählbar | teilweise | F17; Begründungstexte nur Deutsch (dokumentiert) |

## Stichprobe E1–E24

| Befund | Stand | Beleg |
|---|---|---|
| E1 | behoben, **neuer Fehler F3** | Test grün, E01 |
| E2, E3 | behoben | Tests grün, Code gelesen |
| E4, E5, E6/E12 | behoben | Tests grün, Code gelesen |
| E7, E8, E10, E11 | behoben | Tests grün, Code gelesen |
| E9 | behoben | Test grün in beide Richtungen |
| E13, E16, E23 | behoben | Tests grün |
| E14 | teilweise | nur `analyseFen`/`analysePgn`; Doppeltipp sonst offen (U02, F4) |
| E15 | behoben | Test grün |
| E17 | behoben, kleiner Rest | T25: „Nf3“ findet, das angezeigte „Sf3“ nicht |
| E18, E20 | behoben | nur Code gelesen |
| E19 | behoben | gemergtes Manifest: `DUMP` bzw. `exported=false` |
| E21 | behoben | Tests für Brett und Stärkeknöpfe grün |
| E22 | teilweise | F17 |
| E24 | am Gerät offen | kein `z m` in `ic_*.xml`; Turm am Emulator nicht angesehen |

## Was gut war
- Engine: Analyse und Auswertung gleichzeitig, dazu fünfmal schnell Abbrechen und Neustarten, endet mit vollständigem Ergebnis (R02, echtes Stockfish).
- Kamera abgelehnt, Aufnahme mit Aufräumen der Rohdatei, EXIF, große und unlesbare Bilder sind behandelt.
- Kein Leck gefunden: Mats und Bitmaps werden im Erkennungsdienst freigegeben, die zwei Interpreter bestehen einmal je App (gelesen, Speicher nicht gemessen).
- Kein Aufruf über API 26 beim Lesen aufgefallen; Lint nicht wiederholt. Texte de/en haben dieselben Schlüssel.
- Bilder `f_*`: hell, dunkel und Schrift 1,3 ohne Abschneiden, Überlappung oder englischen Text; quer nur F20.
