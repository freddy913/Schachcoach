# Korrekturauftrag F (letzte Runde vor dem Abschlusstest)

Grundlage: pruefung_F.md, Kernstellen am Code gegengelesen. Die V-Punkte für app/ (V1, V4, V5, V8, V9) sind laut Code schon da, nicht erneut anfassen.
Pfade ab `app/src/main/kotlin/de/schachcoach/`. Kleinstmögliche Eingriffe, keine Umbauten. Je Befund ein Test (Vorlagen `/tmp/pruefF/app/src/test/...`). Am Ende ALLE Tests (auch `BildOberflaechenTest`, `KorrekturE*`), Lint und Debug-Bau grün; bestehende Tests nur dort anpassen, wo unten das Verhalten geändert wird, und das im Bericht nennen.

## Wichtig
- **F1** `auswertung/`: (a) Bildschirm anlassen, solange `Laeuft` (`view.keepScreenOn`, beim Verlassen zurücksetzen). (b) Das ViewModel hält einen Cache um die `Engine` (Schlüssel FEN + Suchoptionen, nur nicht abgebrochene Ergebnisse) und gibt ihn dem `PartieAuswerter`; nach dem Hintergrund werden fertige Stellungen nicht neu gesucht. Keine Änderung in `core`. Test R01 mit FakeEngine: Zahl der Suchen.
- **F2** `ui/Navigation.kt`: `bild()`/`mehrbild()` gehen mit `popBackStack(ziel, false)` zum vorhandenen Ziel zurück und navigieren nur, wenn es keins gibt. `AndroidManifest.xml`: `launchMode="singleTask"`. `MehrbildScreen`: Kommen geteilte Bilder und gibt es schon Einträge, erst fragen (Ersetzen / Abbrechen); auch nach wiederhergestellter Sitzung. Tests U01, T03b. Am Gerät: Teilen aus der Galerie bei laufender App.
- **F3** `ui/analyse/AnalyseViewModel`: Nie gespielte Züge dürfen nicht zur Hauptvariante einer Partie werden.
  * Ganze Folge als Hauptvariante (Verhalten E1) nur, wenn `engineSeite == null`, der Baum vorher keinen Zug hatte UND das Ergebnis ein Matt ist (`SetztMatt`/`WirdMattgesetzt`).
  * Sonst beim eigenen Zug: erst `take(schritt)`, dann den eigenen Zug (`macheZurHauptvariante` des neuen Knotens, wenn am Startknoten vorher keine Fortsetzung war), danach bei `engineSeite == null` die restliche Folge als Nebenvariante. Entspricht der eigene Zug `folge[schritt]`, keinen Rest anhängen.
  * „Ab hier selbst ziehen“ und `hinweis()`: nur `take(schritt)`, außer im ersten Fall.
  * Tests: E01 (PGN-Hauptlinie = `e4 e5 Nf3 Nc6`), T07 bleibt grün, Hinweis aus KeinMatt-Ansicht fügt bei schritt 0 nichts ein.
- **F4** `Navigator.partie`: `navigate("analyse/$id") { popUpTo(Ziel.ANALYSE) { inclusive = true }; launchSingleTop = true }`, damit es nie zwei Analysen gibt (die neue lädt aus der DB). `auswertung()` ebenfalls `launchSingleTop`. Tests T17, U02.
- **F5** `bild/BildEintrag.mitEntwurf`: Rochaderechte ergänzen, die erst durch diese Änderung möglich werden (`neu.moeglicheRochaden() - alt.moeglicheRochaden()`); vom Nutzer abgewählte bleiben aus. Test T04 und Abwahl.
- **F6** Feld `korrigiert` im `BildEintrag` (gespeichert, `optBoolean`), gesetzt bei Änderungen von Hand. Screenshot/Foto umschalten bei `korrigiert`: erst bestätigen lassen (Bild und Mehrbild). Test T01.
- **F7** `mehrbild/MehrbildViewModel`: ID und PGN der zuletzt gespeicherten Partie merken (auch in der Sitzung), getrennt von `partieId`. Beim Speichern: PGN gleich -> vorhandene ID; Datensatz existiert und sein PGN ist noch das gemerkte -> aktualisieren; sonst neu. „Ersetzen“ verwirft die Merker. Test T14.
- **F8** Bild-IDs nie wiederverwenden (Zähler in der Sitzung). Nach einer vollständigen Rechnung (`offen == 0`, nicht angehalten) Einträge aus `auswahl` entfernen, die kein Übergang mehr sind oder in `ignorierteAuswahl` stehen; der Hinweis verschwindet bei der nächsten Rechnung. Tests T09, T10.
- **F9** `aendere`: geänderte Stellung setzt auch `OFFEN` auf `FERTIG`; `lies()` überschreibt nur Einträge, die noch `OFFEN` sind. Test T11.

## Klein (nur diese, geringes Risiko)
- **F11** `fruehereKennzahlen`: nur Partien, die vor der aktuellen erstellt wurden (`erstellt`, dann `id`).
- **F12** Unbekannte `Meldung`/`Bildstatus`-Namen beim Laden überspringen bzw. Stand verwerfen, kein Absturz.
- **F13 / F14** Bricht ein Import oder eine Erkennung ab, bleibt kein Eintrag auf `OFFEN` (Status `FEHLER`); beim Abbrechen nach dem Umschalten gilt wieder der vorige Eintrag.
- **F15** Ohne gewähltes Zugrecht, wenn der einzige Verstoß „Gegner steht im Schach“ ist: „Wähle, wer am Zug ist“ zeigen.
- **F16** Hinweis, wenn Bilder über 100 wegfallen.
- **F17** Datumsformat in `MehrbildScreen` mit der App-Sprache.
- **F18** Bei `manuell` Knopf „Automatisch sortieren“ (setzt `manuell=false`, rechnet neu).
- **F19** Nur Beschriftung: bei mehreren gleichen Bildern „Alle N entfernen“.
- **F20** Bei mehreren Kandidaten ist „Übernehmen“ erst nach Antippen einer Auswahl aktiv.
- **F22** `Bildspeicher.importiere` fängt `RuntimeException`.

## Bewusst lassen (in den Abschlussbericht als bekannte Schwächen)
- **F10** durch F4 praktisch erledigt. **F21** „Bild analysieren“ öffnet das letzte Bild. **F23** Einlernen prüft nicht, ob beide Fotos von verschiedenen Seiten sind; das offene Bild wird nicht neu gelesen.
- **F19** Zu Unrecht zusammengefasste Bilder lassen sich nicht trennen. **E17-Rest** Suche findet SAN nur englisch („Nf3“, nicht „Sf3“).
