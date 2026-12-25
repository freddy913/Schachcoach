# Stand 26.12.2026

## Fertig
- Alle vier Etappen sind gebaut, die Debug-APK liegt unter `lieferung/` (im GitHub-Repository als Release-Datei, weil sie über 100 MB groß ist).
- Tests: core 160, vision 25, app 157, alle grün; Lint ohne Fehler.
- Prüfrunden: 5 Prüfberichte und eine Schlussprüfung in `berichte/`, Status aller Befunde in `berichte/chief.md`.

## Auf Android ausgeführt (Emulator, Android 12, x86_64)
Siehe Tabelle in `berichte/geraetetest.md`.

## Offen
- Test auf dem Motorola Signature: echte ARM-Datei von Stockfish, Kamera, Geschwindigkeit, Teilen aus anderen Apps.
- Messung mit echten Screenshots und Fotos des Nutzers (`beispiele/`).
- Ziel „90 % ganze Bretter“ bei Screenshots mit unbekannten Figurensätzen verfehlt (85 %).
- Klein: S2, S3, S5 bis S8 aus `berichte/schlusspruefung.md`.

## Nächster Schritt
APK auf dem Handy installieren, die Liste in `berichte/geraetetest.md` durchgehen, eigene Beispielbilder ablegen und messen.
