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

`flock /tmp/gradle.lock /tmp/bauloop.sh :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` -> `GEBAUT nach 1` (Stand inklusive Arbeiter F):
```
AnalyseViewModelTest 18, AuswertungTest 6, BildOberflaechenTest 18, BildTest 11, BrettmodellTest 7,
FeedbackTexteTest 3, MehrbildTest 9, OberflaechenTest 7, RepositoryTest 5, ScreenshotTest 4
failures="0" errors="0" skipped="0" (alle)
Lint: 0 errors, 19 warnings
```
Warnungen in meinen Dateien: PluralsCandidate (5), ChromeOsAbiSupport (2), UseKtx (1), UnusedResources `stellung_bearbeiten` (1; Fehlalarm, ein Test klickt den Eintrag).
APK `app/build/outputs/apk/debug/app-debug.apk`, 111 MB; `aapt2 dump permissions`: nur CAMERA (plus AndroidX-interne Receiver-Berechtigung), kein INTERNET; libstockfish, opencv, tflite und Modell enthalten.

Screenshots in `app/build/screens` (ohne Präfix `f_`: meine; hell, dunkel, quer, 360dp mit Schrift 1,3) angesehen. Danach behoben: Hinweis-Symbol, abgeschnittener Titel „Gespeichert“, zu kleiner Bereich bei großer Schrift, Balken in der Matt-Ansicht, roter Pfeil der besseren Alternative (jetzt grün). Nach der letzten Farbänderung nur `hell_3_feedback.png` erneut angesehen.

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
