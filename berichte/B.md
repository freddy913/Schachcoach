# Bericht Arbeiter B: core `.engine`, `.feedback`, `.auswertung`

## Öffentliche API

### `de.schachcoach.core.engine`
```kotlin
sealed interface Wertung { Cp(cp: Int); Matt(in_: Int) }           // Sicht der Seite am Zug; Matt(0) = sie ist matt
data class Variante(rang, wertung, tiefe, zuegeUci)
data class Suchergebnis(fen, varianten, besterZug: String?, abgebrochen)
data class Suchoptionen(multiPv=3, zeitMs: Long?=1500, tiefe: Int?=null, mattIn: Int?=null, threads=1, hashMb=64, maxZeitMs=60_000)
sealed interface Spielstaerke { Voll; SkillLevel(stufe: 0..20); Elo(elo: 1320..3190) }
class EngineFehler(meldung, ursache?) : Exception
interface Engine {
  suspend fun analysiere(fen, optionen = Suchoptionen(), fortschritt: (Suchergebnis)->Unit = {}): Suchergebnis
  suspend fun besterZug(fen, staerke = Spielstaerke.Voll, zeitMs: Long = 1000): String?   // null: Partie zu Ende
  suspend fun neuesSpiel()                                                               // ucinewgame
  fun stopp(); fun beenden()
}
class UciEngine(starter: ProzessStarter, zeiten: UciZeiten = UciZeiten(start, stopp, puffer)) : Engine
interface UciProzess { fun sende(zeile); fun liesZeile(): String?; val lebt; fun zerstoere() }
fun interface ProzessStarter { fun starte(): UciProzess }
class BinaerStarter(pfad: String) : ProzessStarter          // Android: "$nativeLibraryDir/libstockfish.so"
object UciParser { fun info(zeile): Variante?; fun besterZug(zeile): String? }
class MattPfad(engine) { suspend fun berechne(fen, optionen = Suchoptionen(), fortschritt = {}): MattErgebnis }
sealed interface MattErgebnis {
  SetztMatt(mattIn, varianten: List<MattVariante>, weitere: List<Variante>, abgebrochen)
  WirdMattgesetzt(mattIn, varianten: List<MattVariante>, abgebrochen)
  KeinMatt(varianten: List<Variante>, abgebrochen)          // App: „Kein erzwungenes Matt gefunden“ + Rang 1
  Beendet(art: Spielende /* MATT, PATT */)
}
data class MattVariante(zuegeUci, mattIn, vollstaendig)    // vollstaendig = Matt steht am Ende auf dem Brett
```
Ungültige FEN (auch fehlender König oder Gegner im Schach) wirft `IllegalArgumentException`, bevor die Engine sie sieht.
Interne Hilfen liegen in `engine.intern` (`brett`, `zugVonUci`, `san`, ...).

### `de.schachcoach.core.feedback`
```kotlin
data class Aussage(schluessel: String, argumente: Map<String, Argument> = emptyMap())
sealed interface Argument { Figur(art: PieceType, feld: Square?); Figuren(liste); Zug(san); Zugfolge(san); Zahl(wert); Feld(feld) }
fun interface Textquelle { fun text(aussage): String; fun texte(aussagen): List<String> }
class VorlagenTextquelle(vorlage: (schluessel: String) -> String?) : Textquelle   // für Android-Ressourcen
object DeutscheTexte : Textquelle { val vorlagen: Map<String, String> }
fun deutscheSan(san): String
enum class Einstufung(schluessel) { BESTER, GUT, UNGENAUIGKEIT, FEHLER, PATZER }
object Bewertung { gewinnProzent(cp|Wertung); verlust(vorher, nachher); einstufung(verlust, ersterEngineZug); genauigkeit(verlust) }
object Merkmale { angreifer, angegriffene, ungedeckte, haengende, tauschwert (SEE), gefesselte, fesselungen, gabelZiele,
                  materialfolge, koenigssicherheit, entwickelteLeichtfiguren, zentrumskontrolle, geschlagen, istRochade }
object ZugMerkmale { vorzuege(board, zug, praefix="gut"|"idee", vorigerSchlag?); schwaechen(board, zug, antwortPv) }
object ZugBewerter {
  fun bewerte(fenVor, zugUci, vor: Suchergebnis, nach: Suchergebnis?, vorigerSchlag: Pair<Square,PieceType>? = null): ZugBewertung
  fun schlag(fenVor, uci): Pair<Square, PieceType>?
}
data class ZugBewertung(fenVor, zugUci, san /*englisch*/, seite, zugNummer, einstufung, verlust, gewinnVorher, gewinnNachher,
  genauigkeit, wertungVorher, wertungNachher?, aussagen, alternative: Alternative?, mattVerpasst: Int?, einzigerZug)
data class Alternative(zugUci /*Pfeil*/, san, warum: List<Aussage>)
```
`nach` darf nur null sein, wenn der Zug die Partie beendet.

### `de.schachcoach.core.auswertung`
```kotlin
class Hinweisgeber(engine) { suspend fun hinweis(fen, optionen = Suchoptionen(multiPv=1)): Hinweis?; fun ausAnalyse(suche): Hinweis? }
data class Hinweis(zugUci, san, begruendung: List<Aussage>)
data class PartieZug(fen /*vor dem Zug*/, zugUci)
enum class Nutzerfarbe { WEISS, SCHWARZ, BEIDE }
class PartieAuswerter(engine) {
  suspend fun auswerte(partie, farbe, optionen = Suchoptionen(zeitMs=700), frueher: List<PartieKennzahlen> = emptyList(),
                       fortschritt: (fertig: Int, gesamt: Int)->Unit = {_,_->}): Auswertung
}
object Auswertungslogik { fun erstelle(zuege: List<ZugBewertung>, farbe, frueher): Auswertung; fun art(b): Schwerpunktart? }
data class Auswertung(zuege, nutzerfarbe, genauigkeitWeiss?, genauigkeitSchwarz?, anzahl, wendepunkte, staerken, schwerpunkte,
  fortschritt, kennzahlen: PartieKennzahlen?, genauigkeitshinweis) { fun zusammenfassung(quelle = DeutscheTexte): String }
data class PartieKennzahlen(genauigkeit, zuege, patzer, fehler, ungenauigkeiten)   // App speichert sie je Partie
data class Wendepunkt(index, bewertung, vonNutzer, erklaerung)
data class Schwerpunkt(art, anzahl, problem: Aussage, uebung: Aussage)
```

## Textschlüssel
Platzhalter: `{x}`, `{x:form}` (nom, akk, dat, dein_nom, dein_akk, dein_dat, ein_dat; Großbuchstabe = Satzanfang), `{n|Einzahl|Mehrzahl}`.

| Schlüssel | Deutscher Text |
|---|---|
| `einstufung.bester` | Bester Zug |
| `einstufung.gut` | Guter Zug |
| `einstufung.ungenauigkeit` | Ungenauigkeit |
| `einstufung.fehler` | Fehler |
| `einstufung.patzer` | Patzer |
| `genauigkeit.eigene_berechnung` | Die Genauigkeit ist eine eigene Berechnung dieser App und nicht mit anderen Plattformen vergleichbar. |
| `matt.gegeben` | Schachmatt! Mit diesem Zug hast du die Partie entschieden. |
| `matt.eingeleitet` | Du hast jetzt ein erzwungenes Matt in {n\|Zug\|Zügen}. |
| `matt.verpasst` | Du hattest ein erzwungenes Matt in {n\|Zug\|Zügen}: {zug} hätte es eingeleitet. |
| `matt.trotzdem_gewonnen` | Deine Stellung ist trotzdem weiterhin klar besser. |
| `matt.laenger` | Es gab ein schnelleres Matt in {n\|Zug\|Zügen}: {zug}. |
| `matt.zugelassen` | Jetzt kann dein Gegner dich in {n\|Zug\|Zügen} erzwungen mattsetzen. |
| `matt.unvermeidbar` | Das Matt gegen dich ließ sich hier schon nicht mehr verhindern. |
| `patt.gegeben` | Patt: Dein Gegner hat keinen legalen Zug und steht nicht im Schach. Die Partie ist damit remis. |
| `gut.gabel` | Gabel: {figur:Dein_nom} greift gleichzeitig {ziele:akk} an. |
| `gut.fesselung` | Fesselung: {figur:Dein_nom} fesselt {ziel:akk}, denn dahinter steht {hinter:nom}. |
| `gut.schlag` | Du schlägst {figur:akk} und bekommst auf diesem Feld mehr, als du hergibst. |
| `gut.zurueckschlagen` | Du schlägst {figur:akk} zurück und stellst damit das Material wieder her. |
| `gut.rettet` | Du bringst {figur:dein_akk} in Sicherheit. |
| `gut.rochade` | Mit der Rochade verlässt dein König die Mitte und dein Turm kommt ins Spiel. |
| `gut.entwicklung` | Du entwickelst {figur:dein_akk}. |
| `gut.zentrum` | Du besetzt mit einem Bauern das Zentrumsfeld {feld}. |
| `gut.umwandlung` | Dein Bauer wird zu {figur:ein_dat}. |
| `idee.matt_gegeben` | Dieser Zug setzt sofort matt. |
| `idee.matt` | Damit leitest du ein erzwungenes Matt in {n\|Zug\|Zügen} ein. |
| `idee.gabel` | Danach greift {figur:dein_nom} gleichzeitig {ziele:akk} an. |
| `idee.fesselung` | Danach fesselt {figur:dein_nom} {ziel:akk}, denn dahinter steht {hinter:nom}. |
| `idee.schlag` | Der Zug schlägt {figur:akk}, und auf diesem Feld bekommst du mehr, als du hergibst. |
| `idee.zurueckschlagen` | Der Zug schlägt {figur:akk} zurück und stellt das Material wieder her. |
| `idee.rettet` | Der Zug sichert {figur:dein_akk}. |
| `idee.rochade` | Die Rochade bringt deinen König aus der Mitte und deinen Turm ins Spiel. |
| `idee.entwicklung` | Der Zug entwickelt {figur:dein_akk}. |
| `idee.zentrum` | Der Zug besetzt mit einem Bauern das Zentrumsfeld {feld}. |
| `idee.umwandlung` | Dein Bauer wird dabei zu {figur:ein_dat}. |
| `figur.zieht_ungedeckt` | {figur:Dein_nom} ist dort angegriffen und ungedeckt. |
| `figur.zieht_schlagbar` | {figur:Dein_nom} ist dort angegriffen und nicht ausreichend gedeckt. |
| `figur.entbloesst` | Durch deinen Zug ist {figur:dein_nom} jetzt angegriffen und nicht ausreichend gedeckt. |
| `figur.haengt_weiterhin` | {figur:Dein_nom} ist weiterhin angegriffen und nicht ausreichend gedeckt. |
| `figur.schlagbar` | {figur:Dein_nom} ist angegriffen und nicht ausreichend gedeckt. |
| `gabel.erlaubt` | Dein Zug erlaubt die Gabel {zug}: Dann greift {figur:nom} gleichzeitig {ziele:dein_akk} an. |
| `fesselung.eigene` | {figur:Dein_nom} ist jetzt gefesselt, weil dahinter dein König steht. |
| `material.verlust` | In der stärksten Antwortfolge ({folge}) verlierst du Material im Wert von {n\|Bauerneinheit\|Bauerneinheiten}. |
| `koenig.rochade_verloren` | Dein König darf danach nicht mehr rochieren. |
| `koenig.rochade_teilweise` | Du verlierst damit eine deiner beiden Rochademöglichkeiten. |
| `koenig.schild` | Der Bauernzug lockert den Bauernschutz vor deinem König. |
| `entwicklung.dame_frueh` | Du ziehst die Dame früh, obwohl deine Springer und Läufer noch kaum entwickelt sind. |
| `alternative.besser` | {zug} war besser: {prozent} % Gewinnchance statt {gespielt} %. |
| `alternative.etwas_besser` | {zug} war noch etwas genauer. |
| `alternative.sicher` | Nach {zug} wäre keine deiner Figuren unzureichend gedeckt. |
| `hinweis.einzig` | Das ist dein einziger legaler Zug. |
| `hinweis.matt_droht` | Achtung: Dir droht ein erzwungenes Matt in {n\|Zug\|Zügen}. Dieser Zug hält am längsten dagegen. |
| `hinweis.engine` | Diesen Zug bewertet die Engine am höchsten (Gewinnchance etwa {prozent} %). |
| `staerke.matt` | Du hast die Partie in Zug {zugnr} mit {zug} durch Matt entschieden. |
| `staerke.taktik` | In Zug {zugnr} hast du mit {zug} eine taktische Gelegenheit genutzt. |
| `staerke.entwicklung` | Du hast in der Eröffnung zügig entwickelt: {n\|Leichtfigur\|Leichtfiguren} bis Zug 10. |
| `staerke.rochade` | Du hast früh rochiert (Zug {zugnr}) und deinen König aus der Mitte gebracht. |
| `staerke.serie` | Von Zug {von} bis Zug {bis} hast du {n\|Zug\|Züge} in Folge ohne Ungenauigkeit gespielt. |
| `staerke.keine_patzer` | Du hast die ganze Partie ohne Patzer gespielt. |
| `staerke.beste_zuege` | Bei {n} von {gesamt} Zügen hast du den besten Zug gefunden. |
| `staerke.eroeffnung` | Deine ersten {n\|Zug\|Züge} waren solide, ohne eine einzige Ungenauigkeit. |
| `staerke.einzelner_zug` | In Zug {zugnr} hast du mit {zug} den besten Zug gefunden. |
| `staerke.keine` | In dieser Partie lässt sich keine Stärke sicher belegen. Die Punkte unten zeigen, wo du ansetzen kannst. |
| `schwerpunkt.matt_verpasst` | Matts erkennen: {n\|verpasstes Matt\|verpasste Matts} in dieser Partie. |
| `schwerpunkt.matt_zugelassen` | Königsgefahr sehen: {n\|Zug hat\|Züge haben} ein erzwungenes Matt gegen dich zugelassen. |
| `schwerpunkt.haengende_figuren` | Figuren decken: Nach {n\|Zug\|Zügen} stand eine Figur unzureichend gedeckt. |
| `schwerpunkt.gabeln` | Gabeln vorhersehen: {n\|Zug hat\|Züge haben} deinem Gegner eine Gabel erlaubt. |
| `schwerpunkt.chancen` | Taktische Chancen nutzen: {n\|Gelegenheit blieb\|Gelegenheiten blieben} ungenutzt. |
| `schwerpunkt.material` | Material zusammenhalten: {n\|Zug hat\|Züge haben} Material gekostet. |
| `schwerpunkt.koenig` | Königssicherheit: {n\|Zug hat\|Züge haben} den Schutz deines Königs geschwächt. |
| `schwerpunkt.eroeffnung` | Eröffnung: {n\|früher Zug hat\|frühe Züge haben} Entwicklung oder Zentrum vernachlässigt. |
| `schwerpunkt.rechnen` | Varianten durchrechnen: {n\|Zug hat\|Züge haben} deutlich Gewinnchancen gekostet. |
| `schwerpunkt.keine` | Aus dieser Partie ergibt sich kein klarer Trainingsschwerpunkt. |
| `uebung.matt_verpasst` | Löse täglich fünf Aufgaben „Matt in 1“ und „Matt in 2“ und prüfe in jeder Stellung zuerst alle Schachgebote. |
| `uebung.matt_zugelassen` | Frage dich vor jedem Zug: Welche Schachgebote hat mein Gegner danach? Spiele dazu die Wendepunkte dieser Partie noch einmal. |
| `uebung.haengende_figuren` | Zähle vor jedem Zug für jede deiner Figuren die Angreifer und Verteidiger. |
| `uebung.gabeln` | Übe Gabelaufgaben mit Springer und Dame und suche nach jedem Gegnerzug nach Doppelangriffen. |
| `uebung.chancen` | Prüfe in jeder Stellung nacheinander Schachgebote, Schlagzüge und Drohungen. Taktikaufgaben helfen dabei. |
| `uebung.material` | Rechne bei jedem Schlagwechsel bis zum letzten Schlagzug und vergleiche das Material. |
| `uebung.koenig` | Rochiere früh und ziehe die Bauern vor deinem König nur mit einem konkreten Grund. |
| `uebung.eroeffnung` | Spiele fünf Partien mit diesem Plan: Zentrumsbauer, Springer und Läufer entwickeln, rochieren, dann erst die Dame. |
| `uebung.rechnen` | Nimm dir bei kritischen Stellungen Zeit für zwei Kandidatenzüge und rechne jeweils die beste Antwort mit. |
| `fortschritt.genauigkeit_besser` | Deine Genauigkeit ist gestiegen: {jetzt} % nach durchschnittlich {frueher} % ({n\|frühere Partie\|frühere Partien}). |
| `fortschritt.genauigkeit_schlechter` | Deine Genauigkeit lag diesmal bei {jetzt} %, zuvor im Schnitt bei {frueher} % ({n\|frühere Partie\|frühere Partien}). |
| `fortschritt.genauigkeit_gleich` | Deine Genauigkeit ist stabil: {jetzt} % nach durchschnittlich {frueher} % ({n\|frühere Partie\|frühere Partien}). |
| `fortschritt.patzer_weniger` | Du hast anteilig weniger gepatzt als in deinen früheren Partien. |
| `fortschritt.patzer_mehr` | Du hast anteilig öfter gepatzt als in deinen früheren Partien. |
| `wendepunkt.gegner` | Zug {zugnr}: Dein Gegner spielte {zug}. Deine Gewinnchance stieg dadurch von {vorher} % auf {nachher} %. |
| `gegner.zug` | Dein Gegner spielte {zug}. |
| `zusammenfassung.titel` | Meine Partieauswertung |
| `zusammenfassung.genauigkeit_weiss` | Genauigkeit Weiß: {prozent} % |
| `zusammenfassung.genauigkeit_schwarz` | Genauigkeit Schwarz: {prozent} % |
| `zusammenfassung.fehlerzahl` | Patzer: {patzer}, Fehler: {fehler}, Ungenauigkeiten: {ungenau} |
| `zusammenfassung.staerken` | Stärken: |
| `zusammenfassung.schwerpunkte` | Daran kannst du arbeiten: |
| `zusammenfassung.fortschritt` | Fortschritt: |

## Entscheidungen
- Der erste Engine-Zug (und ein Mattzug) hat Verlust 0, weil sonst das Rauschen zweier getrennter Suchen den besten Zug abwerten könnte.
- Alle anderen Züge werden als Gewinn% vor minus nach dem Zug aus zwei Suchen berechnet, wie in Teil A §4.
- Lob (`gut.*`) gibt es nur bei „bester/guter Zug“, Schwächen nur ab „Ungenauigkeit“; Matt- und Patt-Aussagen immer.
- Der statische Tausch spielt nur legale Züge durch, damit gefesselte Verteidiger nicht mitzählen.
- Material in der Antwortfolge wird nur bis zur letzten ruhigen Stellung innerhalb von 8 Halbzügen gezählt.
- Ein Wiedernehmen auf demselben Feld zählt nicht als taktischer Gewinn.
- Gegnerzüge in der Auswertung bekommen keine Du-Begründungen (`gegner.zug`, `wendepunkt.gegner`), weil diese sonst die falsche Person anreden.
- Wendepunkte sind bis zu drei Züge mit Verlust ab 10, beide Seiten, in Partiereihenfolge.
- Jeder Fehler zählt nur für einen Schwerpunkt, sortiert nach Summe der Verluste.
- Fortschritt: Genauigkeit ab ±2 Punkten als Änderung, Patzer je 20 Züge ab ±0,5.
- Bei doppeltem Zug in MultiPV zählt die tiefere Zeile und der freie Platz wird mit der letzten Zeile eines anderen Zugs gefüllt (im Test gefunden: sonst nur 2 statt 3 Varianten).
- `stopp()` liefert das Zwischenergebnis, Coroutine-Abbruch verwirft es; `PartieAuswerter` wirft in beiden Fällen `CancellationException`.
- `beenden()` ist nicht endgültig; der nächste Aufruf startet neu (praktisch bei App im Hintergrund).
- Die Hinweisfunktion liegt in `.auswertung`, wie in ARCHITEKTUR.md.

## Bekannte Schwächen
- Die Aussagen zu Deckung sind rein statisch: Zwischenzüge und Mattdrohungen beim Schlagen werden nicht berücksichtigt.
- Gabel erkennt nur direkte Doppelangriffe auf König, wertvollere oder ungedeckte Figuren (keine Bauernziele, keine Abzugsangriffe, keine Königsgabel); Fesselung nur vor König oder Dame.
- Bei kurzen Suchzeiten kann ein gleichwertiger Zug durch Schwankungen zwischen zwei Suchen als Ungenauigkeit gelten.
- „Matt in N“ ist die Angabe der Engine; bei kurzer Suchzeit muss N nicht das kürzeste Matt sein. `vollstaendig=false` muss die App beachten.
- `ZugBewertung.aussagen` sprechen immer die ziehende Seite an; beim Spiel gegen die Engine nur für Nutzerzüge anzeigen.
- `stopp()` wirkt nur auf die laufende Suche, nicht auf eine, die noch auf den Mutex wartet; dafür die Coroutine abbrechen.
- `beenden()` während einer Suche führt dort zu `EngineFehler`.
- `fortschritt` von `analysiere` läuft auf einem IO-Thread.
- Die Engine bekommt nur die FEN, also keine Stellungswiederholung aus der Partiegeschichte.
- Stärken sind einfach gehalten („Figurenkoordination“ wird nicht behauptet); `staerke.taktik` kann auch das Schlagen einer einfach stehengelassenen Figur sein.
- Nicht getestet: Android/ARM, Laufzeit auf dem Handy, tatsächliche Spielschwäche bei Skill Level/Elo (nur die gesendeten Optionen), `stopp()` während der Mattverlängerung.
- Die Tests mit echter Engine hängen von Suchzeiten ab und könnten auf sehr langsamen Maschinen wackeln.

## Testausgabe (tatsächlich ausgeführt)
`OUTDIR=/tmp/bauB tools/offline-test.sh core 'engine|feedback|auswertung'` mit Stockfish 19, letzter Lauf:
```
JUnit version 4.13.2
Time: 111.68
OK (82 tests)
```
Testmethoden je Datei:
```
 10  auswertung/LogikTest.kt
  5  auswertung/PartieTest.kt
  9  engine/MattPfadTest.kt
 15  engine/UciEngineTest.kt
  4  engine/UciParserTest.kt
 22  feedback/AussagenTest.kt
  4  feedback/FormelTest.kt
  4  feedback/MerkmaleTest.kt
  9  feedback/ZugBewerterTest.kt
```
Davor nach der MultiPV-Korrektur drei Läufe mit je `OK (80 tests)`; danach kamen zwei Tests hinzu. Der erste Lauf vor der Korrektur hatte 2 Fehlschläge (79 Tests, „expected:<3> but was:<2>“).
Vollständiges Log mit Beispielauswertungen: `/tmp/bauB_lauf4.log`.
