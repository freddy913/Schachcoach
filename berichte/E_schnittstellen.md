# Schnittstellen der App-Oberfläche (für Arbeiter F)

Alle Pfade unter `app/src/main/kotlin/de/schachcoach/`.

## Ziele registrieren
Deine Dateien (Platzhalter, darfst du ersetzen und um Unterziele erweitern):
`bild/BildZiele.kt` (`fun NavGraphBuilder.bildZiele(container, navigator)`), `mehrbild/MehrbildZiele.kt` (`mehrbildZiele`), `auswertung/AuswertungZiele.kt` (`auswertungZiele`).
Feste Routen in `ui/Navigation.kt`: `Ziel.BILD`, `Ziel.MEHRBILD`, `Ziel.AUSWERTUNG` (`auswertung/{id}`, id: Long = Partie). Navigation.kt musst du nicht ändern.
Grundgerüst: `ui.bausteine.Schirm(titel, onZurueck, aktionen, meldungen) { rand -> ... }`, `IconKnopf`.

## AppContainer (`SchachApp.kt`)
`container.engine` (einzige Engine), `container.einstellungen.aktuell.suchoptionen()`, `container.partien` (Repository), `container.textquelle` (Textquelle aus Ressourcen, für `Auswertung.zusammenfassung(container.textquelle)` und `Aussage`), `container.scope`, `container.context`.
Geteilte Bilder: `container.eingang: MutableStateFlow<List<Uri>>`. Manifest-Intentfilter (SEND, SEND_MULTIPLE, image/*) steht schon; 1 Bild öffnet `bild`, mehrere `mehrbild`. **Nach dem Abholen `eingang.value = emptyList()` setzen.**
Engine-Suchen stoppen, wenn dein Bildschirm nicht sichtbar ist (`LifecycleStartEffect` -> Job abbrechen; bei `isChangingConfigurations` weiterlaufen).

## Navigator (`ui/Navigation.kt`)
- `analyseFen(fen, engineSeite = null, gedreht = false)`: neue Analyse; FEN muss `FenPruefer`-gültig sein (oder nur „Spiel beendet“).
- `analysePgn(pgn)`: neue Analyse einer Partie.
- `partie(id)`: vorhandenen Datensatz öffnen. `auswertung(id)`, `bild()`, `mehrbild()`, `zurueck()`, `start()`.

## Speichern (`daten/PartienRepository.kt`)
- `fuegeGespeicherteEin(titel, pgn): Long` (fertige Partie, z. B. aus Mehrbild), `lade(id): Partie?` (`partie.pgn`, `partie.titel`, `partie.nutzerfarbe`, `partie.gespeichert`)
- `setzeAuswertung(id, farbe: Nutzerfarbe, kennzahlen: PartieKennzahlen?)`, `fruehereKennzahlen(ausser = id)`
- Der Analysebildschirm speichert vor „Auswerten“ und ruft dann `navigator.auswertung(id)`.

## Brett (`ui/brett`)
`Schachbrett(platzierung, modifier, gedreht, ausgewaehlt, ziele, schlagZiele, letzterZug, schachFeld, pfeile: List<Brettpfeil>, markierungen: Map<Square, Color>, onTipp, onZiehen, kannZiehen)`
`platzierung` = FEN oder nur 1. FEN-Feld, darf regelwidrig sein. Quadratisch. Koordinaten/Farbe kommen aus den Einstellungen. Testtags `brett`, `feld_e4`.
`Brettpfeil(von, nach, PfeilArt.HAUPT|FOLGE|NEBEN|HINWEIS|ALTERNATIVE, nummer?)`. Hilfen: `figurenAus(platzierung)`, `figurBild(piece)`.

## Editor (`ui/editor/Stellungseditor.kt`), für die Korrekturansicht
```kotlin
Stellungseditor(entwurf: Stellungsentwurf, onEntwurf, gedreht: Boolean, onDrehen, modifier,
                unsicher: Set<Square> = emptySet(), onFeldBearbeitet: (Square) -> Unit = {},
                kopf: @Composable () -> Unit = {}, aktionen: @Composable () -> Unit = {})
```
Füllt den Platz, scrollt selbst (hoch und quer). Stellungsfehler zeigt er selbst an. `onDrehen` entscheidest du (nur Ansicht drehen oder `Erkennung.gedreht()`). `UnsicherFarbe`, `fehlerText(StellungsFehler)`. `Stellungsentwurf.vonFen` liest auch ein reines Platzierungsfeld.
Aus einer Platzierung: `Stellungsentwurf.vonFen(p)!!.rochadeAusGrundstellung()`.

## Texte, Theme
Eigene Texte in `res/values/strings_bild.xml`, `strings_auswertung.xml` **und** gleichnamig in `values-en/` (sonst Lint-Fehler MissingTranslation). Vorhanden: `R.string.zurueck, abbrechen, uebernehmen, analysieren, drehen, weiss, schwarz, auswertung, start_bild, start_mehrbild`.
Theme: `ui/theme/Theme.kt`; `einstufungsFarbe(Einstufung)`. Feedback-Schlüssel: `ui/FeedbackTexte.kt` (erzeugt von `tools/texte_erzeugen.py`, nicht von Hand ändern).

## Bauen
Nur ein Gradle gleichzeitig. Tests: Robolectric; `app/src/test` hat eine Fake-Engine (`FakeEngine.kt`), die du mitbenutzen kannst.
