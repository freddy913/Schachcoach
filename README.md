# Schachcoach

Android-App für Schachanalyse. Sie liest eine Stellung aus einem Screenshot oder Foto, zeigt den besten Zug oder den Weg zum Matt, erklärt deine Züge auf Deutsch und wertet ganze Partien aus. Alles läuft offline auf dem Handy, ohne Konto und ohne Internet-Berechtigung.

| Erkennung | Feedback | Mehrere Bilder |
|---|---|---|
| ![Erkanntes Brett](docs/bilder/erkennung.png) | ![Zug-Feedback](docs/bilder/feedback.png) | ![Bildfolge](docs/bilder/mehrere-bilder.png) |

| Auswertung | Spielen | Hinweis |
|---|---|---|
| ![Partieauswertung](docs/bilder/auswertung.png) | ![Gegen Stockfish](docs/bilder/spielen.png) | ![Hinweis](docs/bilder/hinweis.png) |

## Was die App kann

- **Bild einlesen:** aus Galerie, Kamera oder über „Teilen“. Unsichere Felder werden markiert und lassen sich antippen und korrigieren.
- **Mehrere Bilder zu einer Partie:** Bilder in beliebiger Reihenfolge; die App sortiert sie, rekonstruiert die Züge und zeigt Lücken.
- **Stellung einrichten:** Figuren setzen oder FEN einfügen.
- **Matt zeigen:** erzwungenes Matt Zug für Zug vorspielen, jederzeit anhalten und selbst weiterziehen. Ohne Matt: beste Fortsetzung.
- **Feedback zu jedem Zug:** bester Zug, guter Zug, Ungenauigkeit, Fehler oder Patzer, mit Begründung und besserer Alternative als Pfeil.
- **Partie auswerten:** Genauigkeit, Wendepunkte, Stärken, höchstens drei Trainingsschwerpunkte, Vergleich mit früheren Partien.
- **Spielen:** gegen Stockfish mit einstellbarer Stärke oder beide Seiten selbst.
- **Speichern:** Partien mit Varianten lokal, Export und Import als PGN.

## Wie sie funktioniert

```mermaid
flowchart LR
    B[Screenshot oder Foto] --> F[Brett finden und entzerren<br/>OpenCV]
    F --> K[64 Felder]
    K --> M[Figur je Feld erkennen<br/>LiteRT-Modell]
    M --> P[Prüfen und korrigieren]
    E[FEN oder Editor] --> S
    P --> S[Stellung]
    S --> SF[Stockfish 19<br/>Bewertung, beste Züge, Matt]
    SF --> R[Feste Regeln<br/>Angriffe, Deckung, Material]
    R --> T[Deutsche Erklärung und Pfeile]
```

1. **Brett finden:** OpenCV sucht das Schachmuster. Bei schrägen Fotos wird die Perspektive herausgerechnet. Klappt es nicht, zieht man die vier Ecken von Hand.
2. **Figuren erkennen:** Ein kleines neuronales Netz ordnet jedes Feld einer von 13 Klassen zu (leer oder sechs Figuren in zwei Farben) und gibt an, wie sicher es ist.
3. **Rechnen:** Stockfish läuft als eigener Prozess und spricht das UCI-Protokoll.
4. **Bewerten:** Der Engine-Wert wird in Gewinnprozente umgerechnet. Der Verlust durch einen Zug entscheidet über die Einstufung, ab 15 Punkten ist es ein Patzer.
5. **Erklären:** Die Texte entstehen aus festen Regeln. Jede Aussage („Dein Turm ist angegriffen“) beruht auf einem berechneten Merkmal der Stellung.

## Welche Modelle drin sind

| | Screenshot-Modell | Foto-Modell | Stockfish 19 |
|---|---|---|---|
| Aufgabe | Figuren in Screenshots | Figuren auf Fotos echter Bretter | Züge und Bewertung |
| Art | kleines CNN, eigenes Training | kleines CNN, eigenes Training | Schach-Engine mit neuronalem Netz (NNUE) |
| Größe | 273.000 Parameter, 1,1 MB | 436.000 Parameter, 1,75 MB | rund 100 MB |
| Eingabe | Feld, 64 × 64 Pixel | Feld mit Platz nach oben, 64 × 96 Pixel | Stellung (FEN) |
| Trainiert mit | selbst erzeugten Brettern aus 12 freien Figurensätzen | 1.442 echten Handyfotos (ChessReD2K) | fertig vom Stockfish-Projekt |

Ein Sprachmodell ist nicht enthalten.

„Mein Brett einlernen“ passt die Fotoerkennung mit zwei Fotos der Grundstellung an ein eigenes Brett an. Dabei wird nichts neu trainiert: Die App merkt sich, wie die Figuren dieses Bretts für das Modell aussehen, und vergleicht damit.

## Wie gut die Erkennung ist

| Bilder | Felder richtig | Ganzes Brett richtig |
|---|---|---|
| 103 selbst gezeichnete Screenshots, meist mit Figuren, die das Modell nicht kannte | 99,5 % | 85 % (Ziel 90 % verfehlt) |
| 306 echte Fotos, die nicht im Training waren | 96,7 % | 78 % |

Diese Werte haben Grenzen: Echte Screenshots aus anderen Schach-Apps wurden nicht gemessen, und alle Fotos zeigen dasselbe Brett. Für andere Bretter ist die Quote vermutlich niedriger. Deshalb zeigt die App jede erkannte Stellung vor der Analyse zur Kontrolle.

## Stand

Alle Funktionen sind gebaut, 342 automatische Tests sind grün. Bedient wurde die App bisher nur in einem Android-12-Emulator, **noch nicht auf einem echten Handy**. Was dort geprüft wurde und was nicht, steht in `berichte/geraetetest.md`.

## APK installieren

Die APK liegt lokal unter `lieferung/`, nicht im Repository (über 100 MB, GitHub-Grenze); sie lässt sich dort von Hand als Release anhängen. Datei `Schachcoach-debug.apk` aufs Handy kopieren, antippen und „Unbekannte Apps installieren“ für den Dateimanager erlauben. Oder per USB: `adb install -r lieferung/Schachcoach-debug.apk`.

Voraussetzung: Android 8.0 oder neuer, 64-Bit-Gerät (arm64-v8a).

## Nur privat nutzen, solange das Fotomodell enthalten ist

`app/src/main/assets/figuren_foto.tflite` ist mit ChessReD trainiert (CC BY-NC-SA 4.0). Vor einer Veröffentlichung oder Weitergabe der App diese Datei entfernen oder mit anderen Daten neu trainieren. Ohne die Datei liest die App weiter Screenshots; Fotos laufen dann über das Screenshot-Modell und werden schlecht erkannt. Einzelheiten in `LIZENZEN.md`.

## Aufbau

| Ordner | Inhalt |
|---|---|
| `core` | Schachlogik, reine JVM. `schach`: FEN, PGN, Varianten (Regeln aus chesslib). `engine`: Stockfish und Matt-Pfade. `feedback`: Zugbewertung und Texte. `auswertung`: ganze Partien. `rekonstruktion`: Züge aus Bildfolgen |
| `vision` | Brett finden, entzerren, ausrichten, einlernen; OpenCV-Java-API, ohne Android |
| `app` | Oberfläche mit Jetpack Compose, Speicher mit Room, Kamera, Galerie, Teilen, LiteRT |
| `ml` | Trainingsdaten, Training und Messung der beiden Modelle (Python), nicht Teil der APK |
| `tools` | Stockfish holen, Figuren und Texte erzeugen, Tests ohne Gradle |
| `berichte` | Entwicklungs- und Prüfberichte mit allen Befunden |

`core` und `vision` kennen Android nicht und lassen sich deshalb am Rechner testen. Die Figurenerkennung steckt hinter dem Interface `FigurenErkenner` und ist austauschbar.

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

## Eigene Beispielbilder

Screenshots nach `beispiele/screenshots`, Fotos nach `beispiele/fotos`, dazu wenn möglich eine `loesungen.csv` (Datei, FEN). Bisher liegen keine vor; die Trefferquote auf deinen Bildern ist deshalb unbekannt.

## Weitere Dokumente

- `AUFTRAG.md`: ursprüngliche Anforderungen
- `ARCHITEKTUR.md`: Module und Schnittstellen
- `ENTSCHEIDUNGEN.md`: getroffene Entscheidungen mit Begründung
- `STAND.md`: was fertig und was offen ist
- `LIZENZEN.md`: Lizenzen von Stockfish (GPL-3.0), Figuren, Bibliotheken und Modellen
