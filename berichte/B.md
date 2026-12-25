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
// ZugBewertung zusätzlich: taktischerGewinn: Boolean = false, entwickeltOderZentrum: Boolean = false
object Nachpruefung {   // wie ZugBewerter.bewerte, sichert „verpasstes/langsameres Matt“ mit langer Suche ab
  suspend fun bewerte(engine, fenVor, zugUci, vor, nach, vorigerSchlag? = null, optionen = Suchoptionen()): ZugBewertung
}
// Merkmale zusätzlich: fremdesSchach(board, von, seite)
```
`nach` darf nur null sein, wenn der Zug die Partie beendet.

### `de.schachcoach.core.auswertung`
```kotlin
class Hinweisgeber(engine) { suspend fun hinweis(fen, optionen = Suchoptionen(multiPv=1), vorigerSchlag? = null): Hinweis?
                              fun ausAnalyse(suche, vorigerSchlag? = null): Hinweis? }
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

97 Schlüssel.

Gegenüber der ersten Fassung **neu**: `gut.zurueckschlagen_ausgleich`, `idee.zurueckschlagen_ausgleich`.
**Geändert**: `gut.zurueckschlagen`, `idee.zurueckschlagen`, `matt.verpasst`, `matt.laenger` (Argumente jetzt `d`, `zug` statt `n`, `zug`), `staerke.beste_zuege`, `staerke.keine`, `schwerpunkt.haengende_figuren`.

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
| `matt.verpasst` | {zug} hätte ein erzwungenes Matt in {n\|Zug\|Zügen} eingeleitet. |
| `matt.trotzdem_gewonnen` | Deine Stellung ist trotzdem weiterhin klar besser. |
| `matt.laenger` | Mit {zug} wäre das Matt {d\|Zug\|Züge} früher gekommen. |
| `matt.zugelassen` | Jetzt kann dein Gegner dich in {n\|Zug\|Zügen} erzwungen mattsetzen. |
| `matt.unvermeidbar` | Das Matt gegen dich ließ sich hier schon nicht mehr verhindern. |
| `patt.gegeben` | Patt: Dein Gegner hat keinen legalen Zug und steht nicht im Schach. Die Partie ist damit remis. |
| `gut.gabel` | Gabel: {figur:Dein_nom} greift gleichzeitig {ziele:akk} an. |
| `gut.fesselung` | Fesselung: {figur:Dein_nom} fesselt {ziel:akk}, denn dahinter steht {hinter:nom}. |
| `gut.schlag` | Du schlägst {figur:akk} und bekommst auf diesem Feld mehr, als du hergibst. |
| `gut.zurueckschlagen` | Du schlägst {figur:akk} zurück. |
| `gut.zurueckschlagen_ausgleich` | Du schlägst {figur:akk} zurück und stellst damit das Material wieder her. |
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
| `idee.zurueckschlagen` | Der Zug schlägt {figur:akk} zurück. |
| `idee.zurueckschlagen_ausgleich` | Der Zug schlägt {figur:akk} zurück und stellt damit das Material wieder her. |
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
| `staerke.beste_zuege` | Bei {n} von {gesamt} Zügen in noch offener Stellung hast du den besten Zug gefunden. |
| `staerke.eroeffnung` | Deine ersten {n\|Zug\|Züge} waren solide, ohne eine einzige Ungenauigkeit. |
| `staerke.einzelner_zug` | In Zug {zugnr} hast du mit {zug} den besten Zug gefunden. |
| `staerke.keine` | In dieser Partie lässt sich keine Stärke sicher belegen. |
| `schwerpunkt.matt_verpasst` | Matts erkennen: {n\|verpasstes Matt\|verpasste Matts} in dieser Partie. |
| `schwerpunkt.matt_zugelassen` | Königsgefahr sehen: {n\|Zug hat\|Züge haben} ein erzwungenes Matt gegen dich zugelassen. |
| `schwerpunkt.haengende_figuren` | Figuren decken: Bei {n\|Zug\|Zügen} blieb danach eine Figur unzureichend gedeckt. |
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

## Pflichten für den App-Arbeiter
- Live-Feedback über `Nachpruefung.bewerte` mit den normalen `Suchoptionen`, nicht über `ZugBewerter.bewerte` direkt.
- `vorigerSchlag` (`ZugBewerter.schlag(fenDavor, uciDavor)`) an Bewertung und Hinweis mitgeben.
- `varianten.isEmpty() && abgebrochen` heißt „abgebrochen“: nicht „Kein erzwungenes Matt“ zeigen; `Hinweisgeber` == null nicht als „Partie zu Ende“ deuten.
- Geänderte und neue Textschlüssel oben als Ressourcen übernehmen.
- Eine `alternative` kann es jetzt auch bei „Bester Zug“ geben (Pfeil zum Matt).

## Entscheidungen
- Der erste Engine-Zug (und ein Mattzug) hat Verlust 0, weil sonst das Rauschen zweier getrennter Suchen den besten Zug abwerten könnte.
- Alle anderen Züge werden als Gewinn% vor minus nach dem Zug aus zwei Suchen berechnet, wie in Teil A §4.
- Lob (`gut.*`) gibt es nur bei „bester/guter Zug“, Schwächen nur ab „Ungenauigkeit“; Matt- und Patt-Aussagen immer.
- Der statische Tausch spielt nur legale Züge durch, damit gefesselte Verteidiger nicht mitzählen.
- Material in der Antwortfolge wird nur bis zur letzten ruhigen Stellung innerhalb von 8 Halbzügen gezählt.
- Ein Wiedernehmen auf demselben Feld zählt nicht als taktischer Gewinn; bringt es mehr als zuvor verloren ging, heißt es `schlag`.
- Gibt ein Zug Schach, gibt es kein `rettet` und kein `alternative.sicher`; bei Schach durch eine andere Figur auch keine Schlag-, Gabel-, Fesselungs-, Entwicklungs-, Zentrums- oder Umwandlungsaussage.
- `staerke.taktik` verlangt: bester Zug, mindestens 10 Punkte Vorsprung vor Variante 2, kein Wiedernehmen, Materialgewinn ab 2 in der Engine-Folge.
- Serie, beste Züge, Eröffnung und Einzelzug zählen nur offene Stellungen (10 bis 95 % Gewinnchance).
- Nachprüfung sucht max(4 × eingestellte Zeit, 3000 ms); „schnelleres Matt“ erst ab 2 Zügen Unterschied.
- Ein Hinweis ohne bekannten Vorgängerzug behauptet bei Materialrückstand keinen Schlaggewinn.
- Verpasstes Matt beim besten Zug ändert die Einstufung nicht (Teil A §4), liefert aber immer den Pfeil.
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
- Viele Züge bekommen keine Begründung (Befund 18, bewusst so: lieber eine Aussage weniger).
- Matt-Aussagen bleiben Engine-Angaben: In der Gegenprüfung fand eine 3-s-Suche bei 1 von 6 `matt.verpasst` doch noch ein Matt (lange Damenendspiel-Mattfolge); die Distanzen in `matt.laenger` sind nicht unabhängig geprüft.
- Nicht getestet: Android/ARM, Laufzeit auf dem Handy, tatsächliche Spielschwäche bei Skill Level/Elo (nur die gesendeten Optionen), `stopp()` während der Mattverlängerung.
- Die Tests mit echter Engine hängen von Suchzeiten ab und könnten auf sehr langsamen Maschinen wackeln.

## Testausgabe (tatsächlich ausgeführt, Stand nach Korrekturrunde)
`OUTDIR=/tmp/bauB tools/offline-test.sh core 'engine|feedback|auswertung'`:
```
JUnit version 4.13.2
Time: 93.232
OK (110 tests)
```
Vor der Korrektur schlugen 15 von 16 Tests in `KorrekturTest` (der 16. ist eine Positiv-Gegenprobe), 4 von 4 in `KorrekturLogikTest` und 2 von 2 in `KorrekturEngineTest` gegen den alten Stand fehl.
Neue Testdateien: `KorrekturTest`, `KorrekturLogikTest`, `KorrekturEngineTest`, `NachpruefungTest`.
Nur wegen neuer Regeln angepasste Testdaten: `LogikTest` (Hilfszug mit `taktischerGewinn = true`), `AussagenTest` (kürzerer Rückschlag-Text, zusätzlicher Fall `idee.zurueckschlagen_ausgleich`), `ZugBewerterTest` (neuer Text `matt.verpasst`).
`python3 -I tools/icu_pruefung.py`: `ICU 74: 13 Muster, 0 Fehler`.

## Maschinelle Gegenprüfung (`/tmp/bauB/gegen`: `Gegen.kt`, `pruefe.py`, `pruefe.log`)
26 erzeugte Partien (Stockfish Skill 1/6 plus Zufallszüge, auch ab Endspiel- und Mittelspielstellungen), 1887 Halbzüge, 90 ms je Stellung; jede Aussage mit python-chess gegen das Brett geprüft.
3857 Aussagen aus 81 Arten: **0 am Brett falsch**. Von den Matt-Behauptungen bestätigte eine kurze Nachsuche 8 nicht; 8 s Suche bestätigt die 7 `matt.eingeleitet`, der achte Fall ist das oben genannte `matt.verpasst`.
In den Partien kamen nicht vor und sind nur durch Unit-Tests gedeckt: siehe Liste.
`patt.gegeben`, `schwerpunkt.keine`, `gegner.zug`.
Grenze der Prüfung: `staerke.*`, `schwerpunkt.*` und `fortschritt.*` wurden auf ihre Bedingungen nachgerechnet, nicht auf ihren Lehrwert.
