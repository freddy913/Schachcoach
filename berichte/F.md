# Bericht Arbeiter F: Bildeingabe, mehrere Bilder, Partieauswertung

## Gebaut
- `de.schachcoach.bild`: Photo Picker (einzeln/mehrfach, ohne Speicherrecht), System-Kamera mit CAMERA-Berechtigung
  (Ablehnung: Hinweis mit Weg in die App-Einstellungen), Teilen-Menü (1 Bild → Bild, mehrere → Partie), Kopie in
  `cacheDir/bilder` mit EXIF-Drehung und höchstens 1600 px, Aufräumen. `LiteRtFigurenErkenner`, Schwelle 0,99 (D.md);
  Fotos gehen in `figuren_foto.tflite` (siehe unten). Korrekturansicht (Brett, Original
  mit Raster, unsichere Felder, Editor, Drehen, Pflicht-Zugrecht, Rochade, en passant, Grund bei Regelverstoß),
  Ecken von Hand mit Lupe und TalkBack-Aktionen.
- `de.schachcoach.mehrbild`: Fortschritt, Abbruch/Fortsetzen, sortierte Liste mit Miniaturen, Ziehen und Pfeilknöpfe,
  Korrigieren/Entfernen/Ergänzen, Übergänge (automatisch, Auswahl mit Pfeilvorschau, Lücke), alle vier
  Ergebnis-Hinweise, Speichern, Analyse, Auswertung, PGN teilen/als Datei.
- `de.schachcoach.auswertung`: Farbfrage einmal, Fortschritt mit Abbruch, Genauigkeit (als eigene Berechnung
  gekennzeichnet), Stärken zuerst, Schwerpunkte mit Übung, Fortschritt nur mit früheren Partien, Canvas-Diagramm,
  Wendepunkte mit Sprung in die Stellung, alle Züge, Teilen der Zusammenfassung; erneutes Öffnen ohne Engine.
- Texte: `strings_bild/mehrbild/auswertung.xml`, `strings_sprache.xml` (de, en).

## Zweiter Schritt: Arbeiter G eingebunden
- Fotomodell: Kacheln über `Kacheln.foto` (wie trainiert), zwei Ausgänge über `runForMultipleInputsOutputs`
  (nach Form zugeordnet), Schwelle 0,99.
- Kamerabilder sind immer „Foto“. Die Korrekturansicht bietet „Screenshot / Foto“ an, falls falsch erkannt.
- „Mein Brett einlernen“ (aus Bildeingabe, Korrekturansicht bei Fotos, Einstellungen): zwei Fotos der Grundstellung,
  Ecken prüfen, Prototypen bilden, lokal speichern, zurücksetzen. Ohne Grundstellung (Güte < 0,2) wird nicht
  gelernt; eingelernt gilt Schwelle 0,9. `einlernen` im Dateinamen wird nicht besonders behandelt.
- Sprache: Standard Deutsch auch auf englischem Gerät; in den Einstellungen auf English umstellbar (`daten/Sprache.kt`,
  Sprache wird in `MainActivity.attachBaseContext` gesetzt, Schriftgröße und Dunkelmodus bleiben). Feedbacktexte
  sind nicht übersetzt und bleiben deutsch.
- **Lizenz Fotomodell: CC BY-NC-SA 4.0, nur privat.** Vor Weitergabe entfernen oder neu trainieren. Im Lizenzbildschirm
  genannt; `assets/lizenzen/cc-by-nc-sa-4.0.txt` ist nur ein Kurzhinweis mit Adresse, nicht der volle Lizenztext.

## Änderungen an fremden Dateien
- `SchachApp.kt`: `AppContainer.erkennung`.
- `res/xml/dateipfade.xml`: Pfad für Kameraaufnahmen.
- `ui/editor/Stellungseditor.kt`: Parameter `zeigeZugrecht`, `zeigeRechte`, `quer` (Standard = altes Verhalten).
- Zweiter Schritt: `SchachApp.kt` (`einlerner`, Sprache für Texte), `MainActivity.kt` (Sprache),
  `daten/Einstellungen.kt` (Feld `sprache`), `ui/einstellungen/EinstellungenScreen.kt` (Sprachwahl, Knopf
  „einlernen“), `LizenzenScreen.kt` (Fotomodell), `ui/Navigation.kt` (Toast), `ui/bausteine/PgnAusgabe.kt`
  (Context), `app/build.gradle.kts` (Sprachen im Bundle nicht aufteilen).
- Neu in `daten`: `AuswertungsSpeicher.kt` (kein Schemawechsel), `Sprache.kt`. `core` und `vision` habe ich nicht geändert.

## Tatsächlich ausgeführt (JVM/Robolectric auf diesem Rechner)
Letzter vollständiger Lauf `:app:testDebugUnitTest` (auch die Tests anderer Arbeiter):
```
de.schachcoach.AnalyseViewModelTest 18 0 0 0
de.schachcoach.AuswertungTest 6 0 0 0
de.schachcoach.BildOberflaechenTest 24 0 0 0
de.schachcoach.BildTest 13 0 0 0
de.schachcoach.BrettmodellTest 7 0 0 0
de.schachcoach.EinlernenTest 2 0 0 0
de.schachcoach.FeedbackTexteTest 3 0 0 0
de.schachcoach.KorrekturEActivityTest 2 0 0 0
de.schachcoach.KorrekturEOberflaecheTest 7 0 0 0
de.schachcoach.KorrekturETest 17 0 0 0
de.schachcoach.MehrbildTest 9 0 0 0
de.schachcoach.OberflaechenTest 7 0 0 0
de.schachcoach.RepositoryTest 5 0 0 0
de.schachcoach.ScreenshotTest 4 0 0 0
de.schachcoach.SpracheGeraetTest 1 0 0 0
de.schachcoach.SpracheTest 1 0 0 0
de.schachcoach.VektorPfadTest 2 0 0 0
gesamt 128 fehler 0 uebersprungen 0      (Spalten: Tests, Fehlschläge, Fehler, übersprungen)
```
Im Lauf davor schlug `einlernenGross` einmal mit 15-s-Zeitüberschreitung fehl (Maschine ausgelastet); allein und im
nächsten Gesamtlauf grün, Test unverändert. Behandelt als Wackler, Ursache nicht nachgewiesen.

`:app:assembleDebug :app:lintDebug`: gebaut, `0 errors, 19 warnings, 2 hints`. APK
`app/build/outputs/apk/debug/app-debug.apk`, 111,9 MB, enthält beide Modelle (Foto `97e0f327…`, Screenshot
`e37b7b37…`); `aapt2 dump permissions`: CAMERA und die app-eigene Receiver-Berechtigung, kein INTERNET.
Andere Arbeiter ändern parallel am Code; Stand ist der dieses Laufs.

Screenshots `app/build/screens/f_*.png` (hell, dunkel, quer, Schrift 1,3; neu: `_10_einlernen*`, `_11_einstellungen`),
angesehen. Die Testbilder darin sind leere karierte Bretter; erkannte Figuren und Einlernen kommen aus der Attrappe.

## Messung Brettfinder + echtes Modell (JVM, OpenCV 4.6, ai-edge-litert, Schwelle 0,99)
Bilder aus `vision/src/test/resources/vision`; Programm `/tmp/e2e/E2e.kt` + `klass.py` (nicht im Projekt).

| Art | Bilder | Brett gefunden | Felder richtig | Bretter richtig | falsche Felder als unsicher markiert | richtige fälschlich markiert |
|---|---|---|---|---|---|---|
| Screenshot (erzeugt) | 44 | 44 | 100,00 % (2816/2816) | 100 % (44/44) | – (0 Fehler) | 4 |
| Foto (synthetisch) | 22 | 22 | 68,47 % (964/1408) | 0 % (0/22) | 406/444 | 151 |

- Screenshot-Ziel (99 % / 90 %) auf diesem Satz erreicht. Die Bilder sind selbst erzeugt, teils mit Figurensätzen
  aus dem Training; echte App-Screenshots sind nicht gemessen. Für fremde Sätze gelten die schlechteren Werte in D.md.
- Die Fotozeile oben ist das **Screenshotmodell** auf synthetischen Fotos (vor Einbindung des Fotomodells).
- Fotomodell: nicht von mir nachgemessen. Laut G.md: Testsatz 96,68 % Felder, 78,4 % Bretter fehlerfrei; Gegenprobe
  wie in der App (44 Bilder) 94,89 % / 70,5 %, also knapp unter dem 95-%-Ziel. Ein Brett, ein Figurensatz, drei
  Handys; auf fremden Brettern nicht gemessen. Einlernen an einem echten fremden Brett ebenfalls nicht gemessen.

## Nicht ausgeführt
- Nichts auf Gerät oder Emulator: LiteRT auf Android, `OpenCVLoader`, `bitmapToMat`, Photo Picker, Kamera-App,
  Berechtigungsdialog, echtes Teilen-Menü, FileProvider mit fremder App, TalkBack, Edge-to-Edge, echtes Prozessende
  (nur durch neue ViewModels nachgestellt), Speicherverbrauch, Laufzeiten.
- Auswertung nur mit FakeEngine, nicht mit Stockfish.
- Der echte Weg Fotomodell + `Kacheln.foto` + Einlernen lief auf keinem Android; Tests nutzen Attrappen für
  Erkennung und Einlernen. Die Sprachumstellung ist nur in Robolectric geprüft.

## Entscheidungen
- System-Kamera statt CameraX: keine neue Bibliothek, keine eigene Kameraansicht, erfüllt Teil B.
- `android.media.ExifInterface`: keine zusätzliche Abhängigkeit.
- Arbeitsstand als JSON neben den Bildern: übersteht Drehen und Prozessende ohne Datenbankänderung.
- Auswertung als JSON je Partie (`filesDir/auswertung`): gespeichert werden die bewerteten Züge, der Rest wird ohne
  Engine neu berechnet; eine geänderte Partie wird neu ausgewertet.
- Die Ansicht folgt der Ausrichtung des Originalbilds, „Drehen“ dreht die Stellung und die Ansicht gemeinsam.
- Bei mehreren Bildern zählt nur Platzierung und freiwillig das Zugrecht; Rochade und en passant sind dort ausgeblendet.
- Auswertung sucht mit MultiPV 2 und der eingestellten Suchzeit.
- Gespeichert wird nur eine lückenlose Partie mit mindestens zwei Stellungen.
- Einstufungszeichen `! ✓ ?! ? ??`, immer mit Farbe und Text.

## Schwächen
- Einlernen verspricht nur wenig: laut G hilft es messbar bei anderen Figurenproportionen (simuliert), sonst kaum.
- Sprachwechsel baut die Activity neu auf.
- Cache: Android darf `cacheDir` bei Speichermangel leeren; dann fehlt der unfertige Arbeitsstand.
- Im Hintergrund angehaltene Auswertung beginnt wieder bei Zug 0.
- Abbrechen der Erkennung wirkt erst zwischen zwei Bildern auf die Rechnung; die Anzeige reagiert sofort.
- Ein neu geteilter Bilderstapel ersetzt die angefangene Zusammenstellung ohne Rückfrage.
- Neue Ecken verwerfen die bisherigen Korrekturen dieses Bildes.
- Lücken ohne Kandidaten verhindern das Speichern; Teilpartien lassen sich nicht einzeln speichern.
- Ziehen zum Umsortieren scrollt die Liste nicht mit (Pfeilknöpfe nutzen).
- Bei 90°-Korrektur der Erkennung passt die Brettansicht nicht zur Lage im Originalbild.
- Auf kleinen Displays mit Schrift 1,3 müssen Original und Palette hereingescrollt werden.
- Gespeicherte Auswertungen gelöschter Partien bleiben als Datei liegen.
- APK-Größe 110 MB (davon Stockfish 101 MB unkomprimiert gelistet).
