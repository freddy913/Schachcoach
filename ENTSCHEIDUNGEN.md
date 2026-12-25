# Entscheidungen

Eine Zeile je Entscheidung. Die Einzelheiten der Module stehen in `berichte/A.md` bis `G.md`.

## Umgebung und Bau
- Gebaut in einer Cloud-Umgebung ohne dein Handy; Gerätetest nur im x86_64-Emulator (Android 12), weil arm64-Emulatoren auf x86-Rechnern nicht starten.
- Stockfish 19 statt 18, weil es die aktuelle stabile Version ist; das offizielle Archiv heißt dort `android-arm64-universal`.
- Für den Emulator wurde Stockfish 19 aus demselben Quelltext für Android x86_64 übersetzt; in der ausgelieferten APK steckt nur die offizielle ARM-Datei.
- LiteRT 1.4.2 statt 2.x, weil die Interpreter-Schnittstelle dort stabil ist und die Bibliothek kleiner bleibt.
- OpenCV 4.14 statt 5.x, weil die Erkennung gegen die 4er-Schnittstelle entwickelt und getestet ist.
- `vision` ist ein reines JVM-Modul, damit die Bretterkennung ohne Gerät testbar ist.

## Schachlogik
- Automatisch übernommen wird bei Bildfolgen nur ein einzelner legaler Zug, wie im Auftrag; alles andere bestätigst du.
- Partien werden als PGN mit Varianten gespeichert, weil das verlustfrei und exportierbar ist.
- Wiedernehmen, Verteidigung und Gabeln werden nur genannt, wenn sie am Brett nachgerechnet sind; im Zweifel fehlt die Aussage.

## Oberfläche
- Deutsch ist immer die Standardsprache, auch auf anders eingestellten Handys; Englisch ist vorbereitet.
- System-Kamera statt eigener Kameraansicht: keine zusätzliche Bibliothek, erfüllt die Anforderung.
- Einstellungen in SharedPreferences, Partien in Room.
- Partieauswertungen liegen je Partie als Datei und werden beim Öffnen nicht neu berechnet.

## Bilderkennung
- Zwei Modelle: eines für Screenshots, eines für Fotos echter Bretter.
- Das Fotomodell ist mit ChessReD trainiert (CC BY-NC-SA 4.0), das du im Auftrag genannt hast: nur private Nutzung, vor einer Weitergabe entfernen oder neu trainieren.
- Der Datensatz von Wölflein und Arandjelović war nicht abrufbar (Fehler 403) und wurde nicht verwendet.
- „Mein Brett einlernen“ ist eingebaut, weil ChessReD nur ein einziges Brett zeigt.
