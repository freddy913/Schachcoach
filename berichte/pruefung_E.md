# Prüfung E: App-Oberfläche, Daten, Manifest, Gradle

Geprüfter Stand: Kopie vom 25.12.2026, ca. 21:10 Uhr, in `/tmp/pruefE`. Arbeiter F hat danach Dateien von E geändert (Sprachwahl in `MainActivity`, `SchachApp`, `Einstellungen`, `EinstellungenScreen`, `Navigation`, `PgnAusgabe`, `LizenzenScreen`). Diese Änderungen sind **nicht** geprüft. `ui/analyse`, `ui/brett`, `ui/editor`, `ui/start`, `ui/gespeichert` und `PartienRepository` waren am Ende unverändert, die Zeilenangaben dort stimmen.

Pfade ohne Angabe: `app/src/main/kotlin/de/schachcoach/`.

**Ausgeführt:** Code gelesen, 33 eigene Robolectric-Gegenproben (`PruefungETest.kt`, `PruefungE2Test.kt` in `/tmp/pruefE/app/src/test/...`, Ausgaben in `/tmp/pruefE_ergebnis.txt`; Kürzel T/U/A/V unten; der Quelltext von V02 bis V05 wurde beim letzten Lauf überschrieben, ihre Ausgaben liegen vor). Alle 68 Screenshots ohne `f_` angesehen, dazu eigene Bilder mit Schrift 1,3 und 2,0 sowie quer (`/tmp/pruefE_bilder`). API-Abgleich der Klassen gegen `api-versions.xml`, gemergtes Manifest und APK-Inhalt gelesen.
**Nicht ausgeführt:** Gerät, Emulator, echte Engine, TalkBack, echte Systemränder, echtes Prozessende. E's vorhandene Tests habe ich nicht als Ganzes wiederholt.

Ergebnis: 0 blockierend, 9 wichtig, 13 klein.

## Wichtig

**E1. Gezeigte Mattlinie geht verloren, sobald man abweicht (Teil B 5)**
- `ui/analyse/AnalyseViewModel.kt:224-241` (`spiele`, `uebernimmFolge`)
- Beleg T07: Matt in 2 (Kf7 Kh7 Dg7#), nach Halbzug 2 selbst Dg2 gezogen. Der Baum enthält nur `Kf7 Kh7 Dg2`. Der eigene Zug ist die Hauptvariante, Dg7# fehlt, der Knopf „Zurück zur Hauptvariante“ erscheint nicht.
- Erwartung: „eigene Züge probieren und später zur Hauptvariante zurückkehren“.
- Vorschlag: die ganze Folge einfügen, zum gezeigten Schritt gehen, dann den eigenen Zug als Variante. Bei „Ab hier selbst ziehen“ genauso.

**E2. Mattsuche bleibt für immer stehen, wenn währenddessen „Wer spielt?“ geändert wird**
- `AnalyseViewModel.kt:288-294` ruft `weiter()`; Zeile 326 bricht die Suche ab, Zeile 328 kehrt wegen `matt != null` zurück.
- Beleg T01: vorher `sucht=MATT laufend=1`, danach `matt != null, ergebnis=null, sucht=null, laufend=0`. Die Karte zeigt dauerhaft „Suche nach erzwungenem Matt“. Die Chips stehen in der Matt-Ansicht direkt darunter.
- Vorschlag: `weiter()` darf eine laufende Mattsuche nicht abbrechen, oder die Auswahl während der Suche sperren.

**E3. „Erneut versuchen“ wirkt nach einem Engine-Fehler in der Mattsuche nicht**
- `AnalyseViewModel.kt:306-309, 328, 342-343`
- Beleg T02: Engine wirft `EngineFehler`, dann funktioniert sie wieder. Nach „Erneut“ ist die Fehlerkarte weg, aber `matt != null, ergebnis=null, sucht=null`. Es läuft keine Suche.
- Vorschlag: in `erneutVersuchen()` bei `matt?.ergebnis == null` erneut `zeigeMatt()` aufrufen. (Fehler beim Engine-Zug selbst: Wiederholen klappt, V04.)

**E4. Import beliebiger Dateien füllt die Liste mit leeren Partien**
- `daten/PartienRepository.kt:43-59`; Dateiauswahl mit `*/*` in `ui/gespeichert/GespeichertScreen.kt:106`
- Beleg T09: ein Satz Brieftext ergibt 1 gespeicherte „Partie“, eine Liste mit drei Sternchen 4, 1 MB Zufallsbytes (wie ein Foto) **1240** Einträge. Jedes `*` beendet eine Partie, und eine Partie ohne einen lesbaren Zug wird trotzdem gespeichert. Mehrfachlöschen gibt es nicht.
- Vorschlag: Partien ohne Zug nur übernehmen, wenn ein FEN-Tag da und kein Fehler gemeldet ist. Binärdateien (NUL-Zeichen) ablehnen. Alles in einer Transaktion.

**E5. „Speichern“ meldet Erfolg, speichert aber nichts, wenn der Entwurf schon aufgeräumt ist**
- `PartienRepository.kt:32,101` (nur 5 Entwürfe), `Datenbank.kt:49-53` (UPDATE ohne Prüfung), `AnalyseViewModel.kt:574-581`
- Beleg T08: Analyse offen, 5 neuere Entwürfe angelegt, dann „Speichern“. Die Oberfläche zeigt `gespeichert=true, titel=Meine Partie`, der Datensatz ist `null`, die Liste leer.
- Weg dorthin: aus der Analyse mehrfach „Stellung bearbeiten“ > „Analysieren“, dann zurück zur ersten.
- Vorschlag: UPDATE soll die Zeilenzahl liefern und bei 0 neu einfügen, oder beim Aufräumen offene Entwürfe schonen.

**E6. „Zug zurücknehmen“ löscht beim Zurückblättern den Rest der Partie ohne Rückfrage**
- `AnalyseViewModel.kt:278-283`, Knopf `ui/analyse/AnalyseScreen.kt:255`
- Beleg T11a: gespeicherte Partie mit 10 Halbzügen, zu 1…e5 geblättert, einmal getippt: Partie leer, in der Datenbank steht nur noch `*`. Kein Rückgängig.
- Vorschlag: nur am Ende der Linie anbieten, sonst nur zurückgehen oder rückfragen.

**E7. Grüner Pfeil „bessere Alternative“ bleibt nach der Antwort der Engine stehen**
- `AnalyseScreen.kt:190-191, 197-200`
- Beleg T06: 1. g4 a5, Weiß am Zug. Auf dem Brett liegt weiter e2-e4 (Alternative zum *vorigen* Zug), die Analyse der aktuellen Stellung nennt a2a3 als besten Zug.
- Folge: im Spiel gegen die Engine sieht der Pfeil wie eine Empfehlung für den jetzigen Zug aus und kann falsch oder illegal sein.
- Vorschlag: Karte stehen lassen, Pfeil nur am bewerteten Knoten zeigen.

**E8. Hinweis während der Engine rechnet, hält das Spiel an**
- `AnalyseViewModel.kt:433-452`; Knopf nur an `LAEUFT` gebunden (`AnalyseScreen.kt:253`)
- Beleg T04: während `ENGINEZUG` getippt. Der Engine-Zug wird abgebrochen, der Hinweis zeigt den besten Zug des *Gegners* (a7a5), danach zieht die Engine nicht mehr. Nach Hintergrund und Rückkehr zieht sie plötzlich doch.
- Beleg T03: Hinweis während der Stellungsanalyse. Danach bleibt `bewertung=null, sucht=null`, also dauerhaft „Noch keine Bewertung“.
- Vorschlag: Knopf bei Engine am Zug sperren und nach dem Hinweis `weiter()` aufrufen.

**E9. Symbole der Statusleiste folgen nicht der Einstellung „Darstellung“**
- `MainActivity.kt` (`enableEdgeToEdge()` ohne Stil), `ui/theme/Theme.kt:66-71`
- Beleg A01: System hell, App auf „Dunkel“: `isAppearanceLightStatusBars` bleibt `true`, auch nach Neuaufbau. Uhr und Akku sind dunkel auf #121514, praktisch unlesbar. Umgekehrt (System dunkel, App hell) gilt dasselbe.
- Vorschlag: bei Themenwechsel `enableEdgeToEdge(SystemBarStyle...)` mit dem App-Wert erneut setzen.

## Klein

**E10. Nutzer kann für die Engine ziehen.** `AnalyseViewModel.kt:170`: gesperrt ist nur `ENGINEZUG`, nicht die Bewertung davor. T05: Nutzer spielt Weiß, zieht während „Dein Zug wird bewertet“ auch e7-e5; das Feedback zu e4 entfällt. Vorschlag: sperren, solange `offenerEngineZug` gilt.

**E11. Feedback fällt bei schnellem Ziehen oder „Matt zeigen“ aus.** `AnalyseViewModel.kt:229, 463`. T12: e4, e5, Sf3 zügig gezogen, bewertet wird nur Sf3. T13: „Matt zeigen“ vor Ende der Bewertung, nach Stopp kein Feedback. Erst Wegblättern und Zurück holt es nach. Vorschlag: Warteschlange statt einer einzelnen ID.

**E12. „Zug zurücknehmen“ ohne eigenen Zug.** T11b: Engine eröffnet als Weiß, Knopf ist aktiv und löscht den Engine-Zug; danach zieht niemand. Vorschlag: erst nach einem eigenen Zug aktivieren.

**E13. FEN-Import verliert Halbzug- und Zugzähler.** `ui/editor/Stellungseditor.kt:376`, `EditorScreen.kt:33,40` (`toFen()` ohne Zähler). V01: `… b - - 98 73` wird als `… b - - 0 1` gespeichert. Zugnummern und 50-Züge-Regel stimmen dann nicht.

**E14. Doppeltipp auf „Analysieren“ öffnet zwei Analysen.** `ui/Navigation.kt:62-67`. U02: Stapel `start, editor, analyse, analyse`, dazu zwei Entwürfe. Vorschlag: Knopf nach dem ersten Tipp sperren.

**E15. Alter Teilen-Intent wird erneut verarbeitet.** `MainActivity.nimmGeteiltes` prüft `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` nicht. A02: Start mit diesem Flag füllt `eingang` wieder mit dem alten Bild.

**E16. „Zuletzt bearbeitet öffnen“ kennt gespeicherte Partien nicht.** `Datenbank.kt:73`, `StartScreen.kt:41`. T17: zuletzt bearbeitet war die gespeicherte Partie 2, geöffnet wird der ältere Entwurf 1.

**E17. Suche.** `PartienRepository.kt:71-72`. T10: `"Magnus "` (Leerzeichen der Tastatur) findet nichts; `"White"` findet Partien nur wegen des PGN-Tag-Namens. Vorschlag: `trim()`, Tag-Namen nicht durchsuchen. Leere Suche, `%`, `_` und Umlaute sind in Ordnung.

**E18. PGN in ISO-8859-1 wird als UTF-8 gelesen.** `GespeichertScreen.kt:88`. V05: „Müller – Weiß“ wird zu „M�ller – Wei�“. Dateien über 2 MB melden nur „Übernommen: 0, mit Fehlern: 1“ ohne Grund (gelesen, nicht ausgeführt).

**E19. Exportierte Testkomponenten in der Auslieferungs-APK.** Geliefert wird die Debug-APK. `app/src/debug/AndroidManifest.xml` exportiert `SelbsttestActivity`, `compose.test.manifest` (`app/build.gradle.kts`, `debugImplementation`) eine leere `androidx.activity.ComponentActivity` mit `exported=true`. Jede App kann beide starten. Vorschlag: `exported=false` bzw. vor der Lieferung entfernen.

**E20. `allowBackup=false` deckt die Geräteübertragung nicht überall ab.** Auf Geräten mancher Hersteller bleibt sie laut [Android-Doku](https://developer.android.com/about/versions/12/behavior-changes-12#backup-restore) trotzdem aktiv. `dataExtractionRules` fehlt, die Lint-Meldung ist in `AndroidManifest.xml` mit `tools:ignore` abgeschaltet. Vorgabe: „nur auf dem Gerät“.

**E21. Barrierefreiheit und Layoutrichtung.**
- Stärkeknöpfe (`AnalyseTeile.kt:317-324`) heißen für TalkBack nur „−“ und „+“ (U03).
- `supportsRtl=true`, aber das Brett spiegelt nur die Figuren: bei RTL liegt a1 bei x=1079, h1 bei x=0 (U01), während Felder und Koordinaten ungespiegelt gezeichnet werden. Betrifft nur Geräte mit RTL-Sprache. Vorschlag: Brett fest auf LTR setzen.
- Bei großer Schrift sitzen Knopfsymbole oberhalb der Textmitte (`Bausteine.kt:66`, `Row` ohne `verticalAlignment`; sichtbar in `gross_3_feedback.png`).

**E22. Feste deutsche Formate.** `Locale.GERMANY` in `AnalyseScreen.kt:93`, `Darstellung.kt:90`, `GespeichertScreen.kt:166`, `EinstellungenScreen.kt`. Bei englischer Oberfläche bleiben Datum und Zahlen deutsch.

## Am Gerät zu klären
- **16-KB-Speicherseiten:** `libstockfish.so` ist ein statisches, nicht verschiebbares Programm mit 4-KB-Ausrichtung (`readelf`: Codesegment Offset mod 16K = 0x3c40, Adresse mod 16K = 0xc40). Auf einem Gerät mit 16-KB-Seiten dürfte der Start scheitern. Am Motorola vorab `adb shell getconf PAGE_SIZE` prüfen. Das ist abgeleitet, nicht ausgeführt.
- **APK-Datei:** `app/build/outputs/apk/debug/app-debug.apk` enthielt um 21:11 Uhr nur `x86_64` (Emulatorbau des Leiters), nicht den Stand aus E.md. Vor der Lieferung ohne `-PemulatorAbi` neu bauen und `lib/arm64-v8a` kontrollieren.
- Zu E's Screenshots: Dialoge der Reihe `gross_*` sind in normaler Schrift gerendert, E hat sie also nicht groß geprüft. Nachgeholt mit 1,3 und 2,0 (Spielen, Speichern): nichts abgeschnitten.

## Auftragspunkte

| Punkt | Stand | Bemerkung |
|---|---|---|
| A §1 ENTSCHEIDUNGEN.md, STAND.md | fehlt | Dateien nicht vorhanden (Leiter); E's Entscheidungen stehen in E.md |
| A §3 Kotlin, Compose, Material 3, hell/dunkel | teilweise | E9 |
| A §3 minSdk 26, targetSdk 37 | erfüllt | API-Abgleich: kein Aufruf über API 26 in app, core, vision, chesslib |
| A §3 chesslib, keine eigene Zuglogik | erfüllt | |
| A §3 Stockfish aus `nativeLibraryDir`, entpackt | erfüllt | Konfiguration richtig; Start auf ARM nicht ausgeführt |
| A §3 Room, allowBackup aus, PGN-Export | erfüllt | Einschränkung E20 |
| A §3 nur Kamera, kein INTERNET | erfüllt | gemergtes Manifest; dazu nur die interne AndroidX-Berechtigung |
| A §3 Texte als Ressourcen, Deutsch, Englisch angelegt | erfüllt | `strings.xml` de/en deckungsgleich; Rest E22 |
| A §3 Lizenzseite, LIZENZEN.md | teilweise | Trainingsdaten laut E noch offen |
| A §4 Bewertung, Matt immer erwähnt | erfüllt | über `Nachpruefung`; Vorzeichen in Anzeige, Balken und Karte richtig |
| A §4 Matt-Anzeige | erfüllt | Texte für Matt, droht, keins; Störungen E2, E3 |
| A §4 MultiPV 3, Suchzeit, Abbruch | erfüllt | |
| A §4 Spielstärke einstellbar, Texte duzen | erfüllt | |
| A §6 Etappen 1, 2: Unit-Tests, Lint | erfüllt | laut E.md; nicht wiederholt. Gerätebedienung offen |
| A §7 Drehen, Hintergrund, Abbruch | teilweise | Drehen und Hintergrund in Robolectric in Ordnung; Datenverlust E5, E6 |
| A §7 README, `lieferung/` | fehlt | noch nicht angelegt (Leiter) |
| B 3 Stellung einrichten, FEN | teilweise | E13 |
| B 4 Visualisierung | teilweise | Animation, Pfeile, Punkte/Ringe, Sonderzüge da; E2, E3 |
| B 5 Unterbrechen, selbst spielen, zurückkehren | teilweise | E1 |
| B 6 Feedback zu jedem Zug | teilweise | E7, E11 |
| B 8 Engine als Gegner oder beide Seiten | teilweise | E8, E10, E12 |
| B 9 Navigation mit Varianten | erfüllt | |
| B 10 Hinweis | teilweise | E8 |
| B 11 Speichern und Laden | teilweise | E4, E5, E6 |
| Technische Vorgaben (Deutsch, lokal, keine Werbung) | erfüllt | |

## Was gut war
- Veraltete Analysen kommen nicht durch: nach drei schnellen Zügen und einem absichtlich verspäteten Fortschritt passt die Bewertung zur aktuellen Stellung (T12).
- Die Engine zieht nach Navigieren, Hintergrund oder Zurück während ihrer Suche nicht unerwünscht (T14). Engine als Weiß eröffnet. Partieende gegen die Engine sauber (V03).
- Zugbaum wird nur auf dem Main-Thread geändert, Schnappschüsse sind unveränderlich, der jeweils neueste Stand gewinnt beim Sichern.
- Löschen der Variante, in der man steht, auch bei offener Matt-Ansicht ohne Fehler (T15).
- Echte Activity mitten im Umwandlungsdialog neu aufgebaut: Dialog bleibt, der Zug lässt sich spielen (V02). Fehlende Engine-Datei führt zur Fehlerkarte, nicht zum Absturz.
- FileProvider-Pfade und Dateinamen halten Schrägstriche, `..`, Emoji und lange Umlauttitel aus (T16). Geteilte `file:`-Adressen werden abgewiesen.
- Screenshots: in hell, dunkel, quer und groß nichts abgeschnitten, überlappt oder englisch, außer der Symbolhöhe in E21.
