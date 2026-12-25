# Schachcoach

Android-App für Schachanalyse: Bilder und Fotos einlesen, Stellungen einrichten, Matt-Wege zeigen, gegen Stockfish spielen, Partien auswerten. Läuft vollständig offline (keine INTERNET-Berechtigung).

## APK installieren

`lieferung/Schachcoach-debug.apk` aufs Handy kopieren, antippen und „Unbekannte Apps installieren“ für den Dateimanager erlauben. Oder per USB: `adb install -r lieferung/Schachcoach-debug.apk`.

Voraussetzung: Android 8.0 oder neuer, 64-Bit-Gerät (arm64-v8a).

## Selbst bauen

Nötig: JDK 17 oder neuer, Android SDK mit `platforms;android-37.2` und Build-Tools, Internet für die Bibliotheken.

```bash
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties
tools/stockfish-holen.sh --rechner        # lädt Stockfish 19 für Handy und Rechner, prüft SHA-256
./gradlew :app:assembleDebug              # APK: app/build/outputs/apk/debug/app-debug.apk
```

## Tests

```bash
export STOCKFISH=$PWD/toolchain/stockfish/stockfish-linux-x86-64-universal   # echte Suchen in den core-Tests
./gradlew :core:test :vision:test :app:testDebugUnitTest :app:lintDebug
```

Ohne `STOCKFISH` schlagen die Engine-Tests fehl; das ist Absicht. Bildschirmfotos der Oberfläche landen in `app/build/screens`.

Auf dem Gerät prüft `adb shell am start -n de.schachcoach/.SelbsttestActivity` (nur Debug-Version) Stockfish, OpenCV, LiteRT und PGN; Ergebnis im Logcat unter `SELBSTTEST`.

Für einen x86-Emulator: ein für Android x86_64 gebautes Stockfish nach `app/emulator/jniLibs/x86_64/libstockfish.so` legen und mit `-PemulatorAbi=x86_64` bauen. Diese Variante nie ausliefern.

## Aufbau

| Modul | Inhalt |
|---|---|
| `core` | Schachlogik (chesslib), FEN/PGN, Varianten, Zugrekonstruktion, UCI-Anbindung, Matt-Pfade, Feedback, Partieauswertung; reine JVM |
| `vision` | Brettfinder, Entzerrung, Ausrichtung, Einlernen; OpenCV-Java-API, ohne Android |
| `app` | Compose-Oberfläche, Room, Kamera/Galerie/Teilen, LiteRT |
| `ml` | Trainingsdaten, Training und Messung der beiden Modelle (Python), nicht Teil der APK |

Mehr in `ARCHITEKTUR.md`, Entscheidungen in `ENTSCHEIDUNGEN.md`, Stand in `STAND.md`, Lizenzen in `LIZENZEN.md`, Prüfberichte in `berichte/`.
