# Gerätetest

Emulator, Android 12 (API 31), x86_64, ohne Hardwarebeschleunigung. Emulatorfassung der App mit denselben Quellen; Stockfish 19 dafür aus demselben Quelltext für x86_64 übersetzt. Am 25./26.12.2026 vom Leiter bedient, kein Absturz der App im Logcat.

| Nr. | Funktion | Im Emulator ausprobiert | Dort nicht geprüft |
|---|---|---|---|
| 1 | Bild-Eingabe | Screenshot und echtes Brettfoto (ChessReD-Testbild) aus der Galerie, je 64 von 64 Feldern richtig, Zugrecht, Analyse | Kamera, Teilen aus einer anderen App, Ecken ziehen, Einlernen |
| 2 | Mehrere Bilder | vier Bilder ungeordnet, eines ausgelassen: sortiert, zwei Züge automatisch, Lücke bestätigt, gespeichert | Reihenfolge ziehen |
| 3 | Stellung einrichten | Editor, FEN-Eingabe, Fehlermeldung bei ungültiger FEN | Palette setzen |
| 4 | Visualisierung | Matt in 3 gefunden und bis zum Matt vorgespielt, legale Züge als Punkte und Ringe | Alternativen als Pfeile |
| 5 | Unterbrechen, selbst spielen | eigene Züge von einer Stellung aus, Rückkehrknopf | Anhalten mitten im Abspielen |
| 6 | Feedback | Ungenauigkeit mit Begründung und Pfeil, bester Zug | |
| 7 | Auswertung | Partie aus 2. ausgewertet, Farbfrage, Genauigkeit, Stärken, Verlauf | lange Partie, Fortschritt |
| 8 | Engine als Gegner | als Schwarz gespielt, Engine zieht selbst | alle Stärken |
| 9 | Navigation, Varianten | zurück, zweite Fortsetzung als Variante | |
| 10 | Hinweis | Rochade mit Begründung und Pfeil | |
| 11 | Speichern, Laden | Partie nach Neustart in der Liste, Teilen-Auswahl öffnet sich | Import, Datei-Export |

Außerdem: Drehen, Hintergrund und Rückkehr ohne Datenverlust; Neustart und Fotoerkennung im Flugmodus. Selbsttest: Stockfish, OpenCV 4.14, LiteRT und PGN in Ordnung.

Was im Emulator fehlt, ist durch Tests am Rechner (Robolectric) abgedeckt, außer Kamera und Teilen aus fremden Apps.

Die ausgelieferte ARM-Datei von Stockfish wurde am Rechner unter QEMU gestartet (Matt in 3 gefunden), nicht auf einem Handy.

Nach dem Emulatortest wurde nur noch S1 geändert (eine Zeile, eigener Test); die ausgelieferte APK selbst ist auf keinem Gerät gelaufen.

## Auf dem Motorola zu prüfen
1. App startet, „Stellung einrichten“ → „Analysieren“ zeigt eine Bewertung.
2. Foto vom eigenen Brett, danach „Mein Brett einlernen“ und noch einmal.
3. Screenshot aus der eigenen Schach-App über „Teilen“ an Schachcoach senden.
4. Dauer der Erkennung.
