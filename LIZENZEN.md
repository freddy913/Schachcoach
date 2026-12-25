# Lizenzen

| Bestandteil | Lizenz | Quelle | Verwendung |
|---|---|---|---|
| Stockfish 19 (Android ARMv8, unverändert) | GPL-3.0 | github.com/official-stockfish/Stockfish, Tag sf_19 (`tools/stockfish-holen.sh`) | in der APK als `libstockfish.so` |
| Figurensatz cburnett, Colin M. L. Burnett | GPL-2.0 oder neuer | github.com/lichess-org/lila, `public/piece/cburnett` | in der APK als VectorDrawables (`tools/figuren_erzeugen.py`) |
| chesslib | Apache-2.0 | github.com/bhlangonijr/chesslib | in der APK |
| OpenCV | Apache-2.0 | opencv.org | in der APK |
| LiteRT | Apache-2.0 | Google | in der APK |
| AndroidX, Jetpack Compose, Room, Kotlin | Apache-2.0 | Google, JetBrains | in der APK |
| App-Symbol und Oberflächensymbole | eigene Zeichnungen | | in der APK |

Die Lizenztexte liegen offline unter `app/src/main/assets/lizenzen/` und sind in der App unter Einstellungen > Lizenzen lesbar.

## Erkennungsmodelle

| Datei | Trainiert mit | Bedingung |
|---|---|---|
| `figuren_screenshot.tflite` | selbst erzeugte Bretter aus freien lichess-Figurensätzen (GPLv2+, GPLv3+, AGPLv3+, MIT, Apache-2.0, CC0, CC BY 4.0) | mit GPL-3.0 vereinbar |
| `figuren_foto.tflite` | ChessReD2K, A. Masouris und J. van Gemert, TU Delft, **CC BY-NC-SA 4.0** | **nur private, nicht kommerzielle Nutzung; vor jeder Weitergabe der App entfernen oder neu trainieren** |

Namensnennung nach CC BY 4.0: Figurensatz „kiwen-suwi“ von neverRare (github.com/neverRare) und „Firi“ von James Faure (github.com/jfaure/Firi-pieceset); für das Training gerendert und verändert.

Alle Sätze mit Autor und Lizenz: `ml/LIZENZEN_DATEN.md`.

## Testbilder

Die erzeugten Bilder in `vision/src/test/resources/vision` nutzen cburnett und merida (GPLv2+), chessnut (Apache-2.0), fantasy (MIT) und rhosgfx (CC0). Sie sind nicht Teil der APK.
