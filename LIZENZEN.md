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

## Noch zu prüfen
- Die Testbilder in `vision/src/test/resources/vision` und die Trainingsdaten in `ml/` nutzen weitere Figurensätze aus lila (merida, chessnut, fantasy, rhosgfx). Sie sind nicht Teil der APK; ihre Lizenzen (lila `COPYING.md`) und die Angaben zum Modell sind hier noch nachzutragen (Arbeiter C/D).
