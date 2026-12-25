# Arbeiter E: App-Oberfläche (Gerüst, Etappen 1 und 2)

## Gebaut (`app/src/main/kotlin/de/schachcoach/`)
- Gerüst: `SchachApp`/`AppContainer` (eine UciEngine, Room, Einstellungen, Textquelle), Navigation, Theme hell/dunkel, Startseite, Einstellungen, Lizenzseite offline (`assets/lizenzen`), adaptives App-Symbol, Share-Intent für Bilder.
- `ui/brett/Schachbrett`: Drehen, Koordinaten, Tippen und Ziehen, Zielpunkte/-ringe, letzter Zug, Schach, Pfeile mit Nummern, Markierungen, Zuganimation, TalkBack je Feld.
- `ui/editor`: Palette, Verschieben/Entfernen, Zugrecht, Rochade, en passant, Grundstellung, Leeren, Drehen, FEN mit Fehlertexten.
- `ui/analyse`: Bewertung aus Sicht von Weiß, Zugliste mit Varianten, Matt zeigen (Abspielen, Pause, Schritt, Stopp, Alternativen, selbst weiterziehen), Feedback über `Nachpruefung`, Hinweis, Umwandlung, Partieende, Spiel gegen die Engine mit Zurücknehmen, Abbrechen.
- `daten`, `ui/gespeichert`: Room, Autosicherung samt Position, Suchen, Umbenennen, Löschen mit Rückgängig, PGN teilen/als Datei/Import.
- Werkzeuge: `tools/figuren_erzeugen.py`, `tools/texte_erzeugen.py` (97 Feedback-Texte; Test prüft Gleichstand mit core). `LIZENZEN.md`, `berichte/E_schnittstellen.md`.

## Ausgeführt
Nur Bau, Robolectric (mit Fake-Engine) und Lint. **Kein Emulator, kein Gerät** (macht der Leiter): echte Engine-Anbindung, Stockfish-Start, Teilen/Dateiauswahl, Ziehen mit Finger, TalkBack, predictive back, Ränder auf echtem Gerät, Prozessende und Drehen der Activity sind dort ungeprüft. Geprüft ist stattdessen: neues ViewModel aus der DB, `StateRestorationTester` für den Editor.

`flock /tmp/gradle.lock /tmp/bauloop.sh :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` -> `GEBAUT nach 1` (nach der Korrekturrunde, inklusive Arbeiter F):
```
AnalyseViewModelTest 18, AuswertungTest 6, BildOberflaechenTest 24, BildTest 13, BrettmodellTest 7,
EinlernenTest 2, FeedbackTexteTest 3, KorrekturEActivityTest 2, KorrekturEOberflaecheTest 7,
KorrekturETest 17, MehrbildTest 9, OberflaechenTest 7, RepositoryTest 5, ScreenshotTest 4,
SpracheGeraetTest 1, SpracheTest 1, VektorPfadTest 2  = 128, 0 Fehler, 0 übersprungen
Lint: 0 errors, 19 warnings, 2 hints
```
APK `app/build/outputs/apk/debug/app-debug.apk` (25.12., 22:31), 112 MB, nur `lib/arm64-v8a`.

Screenshots in `app/build/screens` beim ersten Durchgang angesehen; nach der Korrekturrunde nur Feedback-Ansicht hell, dunkel und groß.

## Korrekturrunde (E1–E24)
- Alle behoben. Vor der Änderung schlugen die Reproduktionstests für E1–E17, E21–E23 fehl (Gegenfall E1 Engine-Spiel und E23 ohne Varianten waren schon richtig); der E18-Test entstand danach.
- E19, E20 am gemergten Manifest geprüft, ohne eigenen Test. Zusätzlich `fullBackupContent="false"`.
- E24: `tools/figuren_erzeugen.py` schreibt nur noch absolute Befehle; alle 12 Figuren neu erzeugt; mit `rsvg-convert` pixelgleich zu vorher. Keine `ic_*.xml` mit `z m`. Robolectric zeigt den Fehler nicht: **am Emulator nachsehen**.
- Zwei vorhandene Erwartungen an die neuen Vorgaben angepasst: `AnalyseViewModelTest` (E1: nach „Ab hier“ bleibt die ganze Folge erhalten), `RepositoryTest` (E16: gespeicherte Partie zählt als zuletzt bearbeitet).

Durch Tests gefunden und behoben: Der Editor las nach dem ersten Zug einen veralteten Entwurf (gemerkter Funktionsverweis in den Brettgesten).

## Entscheidungen
- Ein geöffneter gespeicherter Stand wird direkt fortgeschrieben, damit nichts verloren geht; neue Analysen sind Entwürfe (die letzten 5 bleiben).
- Die Position im Zugbaum wird als Kind-Index-Pfad gespeichert, weil PGN sie nicht kennt.
- SharedPreferences statt DataStore, eigene Vektorsymbole statt Icon-Bibliothek: keine neue Abhängigkeit.
- Feedbacktexte sind `translatable="false"`, weil ihre Platzhalterformen deutsche Grammatik sind; die übrige Oberfläche hat values-en.
- Die Engine zieht nur nach einem Zug am Blattknoten oder auf Wunsch, nicht beim Zurückblättern.
- Bei niedrigem Platz unter dem Brett scrollt die ganze Analyseseite, damit das Brett groß bleibt.
- Lizenztexte liegen in `assets/lizenzen` statt `res/raw`.
- `ml/modell/figuren_screenshot.tflite` wurde nach `app/src/main/assets` kopiert (keine automatische Kopie bei neuem Modell).

## Bekannte Schwächen
- Die Einstellung „Figurensymbole“ wirkt auf Zugliste, Pfeiltexte und Überschriften, nicht in Feedback-Sätzen (dort K D T L S).
- Feedback und Hinweis überstehen Drehen, aber kein Prozessende.
- Zug-Feedback wird nur für in dieser Sitzung selbst gespielte Züge berechnet (ganze Partien: Auswertung).
- Die Stärke 0–20 ist Skill Level, keine Elo-Angabe.
- Auf englischen Geräten ist die Oberfläche englisch, das Feedback deutsch.
- `LIZENZEN.md`: Lizenzen der Trainings- und Testfigurensätze (Arbeiter C/D) noch nachzutragen.

## Letzte Korrekturrunde (F3, F4, Reste von E14, E17, E22)
- F3: Die ganze gezeigte Folge wird nur noch zur Linie, wenn beide Seiten selbst ziehen, noch kein Zug da war und sie ein Matt zeigt; sonst bleibt der gespielte Zug Hauptlinie und der Rest Nebenvariante. „Ab hier“ und „Hinweis“ übernehmen nur das Gezeigte.
- F4/E14: `Navigator.partie` ersetzt eine vorhandene Analyse; alle übrigen eigenen Ziele sind `launchSingleTop` (`bild`/`mehrbild` gehören zu F2). Folge: Wer aus einer Analyse in den Editor geht und neu analysiert, kommt mit „Zurück“ nicht mehr zur alten Analyse (sie ist als Entwurf in der Datenbank).
- E17: Die Suche findet Züge auch in deutscher Notation. E22/F17: Datum im Titel aus mehreren Bildern folgt der App-Sprache.
- Tests `KorrekturFAnalyseTest` (4), `KorrekturFNavigationTest` (1), `KorrekturFDatumTest` (1): vorher alle 6 rot, jetzt grün.
- Gesamtlauf 25.12., 23:18: `assembleDebug` ok, Lint 0 errors/19 warnings, 150 Tests, davon 12 rot: die 10 in `KorrekturFBildTest` und 2 `f02…` in `BildOberflaechenTest`, an denen Arbeiter F gerade noch arbeitet. Der Abschlusslauf nach F steht aus.
