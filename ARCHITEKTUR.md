# Architektur (verbindlich für alle Agenten)

Gradle-Module (Kotlin): `:core` (reine JVM, kein Android), `:vision` (OpenCV-Java-API, kein sonstiges Android), `:app` (Compose, Room, Kamera, LiteRT). Dazu `ml/` (Python, Training), nicht Teil der APK.
Paketwurzel `de.schachcoach`. Kommentare Deutsch, Bezeichner Deutsch oder Englisch, aber konsistent mit diesem Dokument.

## core: `de.schachcoach.core`
Alle Regeln kommen aus chesslib (`com.github.bhlangonijr.chesslib`), keine eigene Zuglogik. chesslib-Typen dürfen in der API auftauchen (Board, Move, Side, Piece, Square).

### `.schach` (Arbeiter A)
```kotlin
sealed interface FenErgebnis { data class Ok(val fen: String): FenErgebnis; data class Fehler(val gruende: List<StellungsFehler>): FenErgebnis }
enum class StellungsFehler { SYNTAX, WEISSER_KOENIG_FEHLT, SCHWARZER_KOENIG_FEHLT, ZU_VIELE_KOENIGE, BAUER_AUF_GRUNDREIHE, ZU_VIELE_FIGUREN, GEGNER_STEHT_IM_SCHACH, ROCHADE_UNMOEGLICH, EN_PASSANT_UNMOEGLICH, SPIEL_BEENDET }
object FenPruefer { fun pruefe(text: String): FenErgebnis }          // toleriert fehlende Zähler
data class Stellungsentwurf(val felder: Map<Square, Piece>, val amZug: Side, val rochade: Set<Rochade>, val enPassant: Square?) // Editor; mit mutierenden Kopierfunktionen, toFen(), vonFen(), rochadeAusGrundstellung()
class Zugbaum                                                       // Partie mit Varianten: Knoten(id, zug, san, fen, kinder, kommentar), Hauptvariante, aktueller Knoten, vor/zurueck/gehZu/zieh/befoerdere/loesche; unveränderliche Snapshots für Compose
object Zuege { legaleZuege(fen, von?), art(zug): Set<Zugart> (SCHLAG, ROCHADE, EN_PASSANT, UMWANDLUNG, SCHACH, MATT, PATT), san(fen, zug), nachUci/vonUci, status(fen) }
object Pgn { fun export(...): String; fun import(text): List<...> }  // Varianten, SetUp/FEN-Tags, Kommentare
```
### `.rekonstruktion` (Arbeiter A)
Eingang: ungeordnete Liste von Figurenbildern (nur Platzierung, evtl. Seite am Zug unbekannt). Sortieren, Duplikate zusammenfassen, zwischen Nachbarn genau EIN legaler Zug automatisch; sonst Lücke mit Kandidaten (bis 3 Halbzüge) oder Lücke ohne Kandidaten; Nutzerauswahl; Reihenfolge manuell änderbar; Ergebnis -> Zugbaum/PGN mit SetUp/FEN, wenn nicht Grundstellung.

### `.engine` (Arbeiter B)
```kotlin
sealed interface Wertung { data class Cp(val cp: Int): Wertung; data class Matt(val in_: Int): Wertung }  // aus Sicht der Seite am Zug
data class Variante(val rang: Int, val wertung: Wertung, val tiefe: Int, val zuegeUci: List<String>)
data class Suchergebnis(val fen: String, val varianten: List<Variante>, val besterZug: String?, val abgebrochen: Boolean)
interface Engine { suspend fun analysiere(fen, optionen, fortschritt: (Suchergebnis)->Unit): Suchergebnis; suspend fun besterZug(fen, staerke, zeitMs): String?; fun stopp(); fun beenden() }
class UciEngine(starter: ProzessStarter): Engine                     // Prozessstart gekapselt; Android übergibt nativeLibraryDir-Pfad
class MattPfad { suspend fun berechne(...) }                         // verlängert PV bis Matt auf dem Brett steht, prüft Legalität
```
### `.feedback` (Arbeiter B)
Zugbewertung (Formeln aus AUFTRAG.md Teil A §4), Merkmale (Angriffe, Deckung, Material, Königssicherheit), Begründung als strukturierte Daten `Aussage(schluessel, argumente)`; Text entsteht über `Textquelle` (Interface) – Standardimplementierung `DeutscheTexte` in core für Tests; die App bildet die Schlüssel auf Android-Ressourcen ab.
### `.auswertung` (Arbeiter B)
Partieauswertung, Genauigkeit, Wendepunkte, Stärken, 2–3 Schwerpunkte mit Übung, Fortschritt, teilbare Zusammenfassung, Hinweisfunktion.

## vision: `de.schachcoach.vision` (Arbeiter C)
```kotlin
interface FigurenErkenner { fun klassifiziere(felder: List<Mat>): Array<FloatArray> }  // 64 Felder RGB 64x64 -> je 13 Wahrscheinlichkeiten
// Klassenreihenfolge: leer, P,N,B,R,Q,K, p,n,b,r,q,k
class Brettfinder { fun finde(bild: Mat): Brettfund? }   // Ecken (4), Konfidenz, Art SCREENSHOT/FOTO, entzerrtes Brett 512x512
class Bilderkennung(finder, erkenner) { fun erkenne(bild: Mat): Erkennung } // Felder, Konfidenzen, unsichere Felder, Ausrichtung + Sicherheit, Meldungen, Rochadeannahme
```
## ml (Arbeiter D)
Trainingsdaten erzeugen, CNN trainieren, `ml/modell/figuren_screenshot.tflite` (Eingabe [N,64,64,3] float32 0..1 RGB, Ausgabe [N,13] Softmax), Messung gegen die Testbilder.

## Offline bauen und testen
`tools/offline-test.sh core|vision [Klassen-Regex]` (Gradle/Maven Central sind in der Bauumgebung gesperrt). Eigenes `OUTDIR=/tmp/xyz` setzen, wenn mehrere Agenten parallel bauen. Stockfish 19 für Tests: Umgebungsvariable `STOCKFISH`.
