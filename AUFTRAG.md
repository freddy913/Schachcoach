# Auftrag: Schachanalyse-App für Android

Teil A regelt, wie du arbeitest und was bereits entschieden ist. Teil B ist die vollständige Anforderungsliste. Bei Widersprüchen gilt Teil A.

# Teil A: Arbeitsweise und Festlegungen

## 1. Arbeite ohne Zwischenfragen durch

Setze alle Etappen in einem Zug um. Warte nicht nach jeder Etappe auf Feedback.

- Ist etwas offen, wähle die einfachste Lösung, die Teil B erfüllt, und notiere sie mit einem Satz Begründung in `ENTSCHEIDUNGEN.md`.
- Halte den Arbeitsstand in `STAND.md` fest: fertig, offen, nächster Schritt. Lies die Datei zu Beginn jeder Sitzung und mach dort weiter.
- Lege ein lokales Git-Repository an und committe nach jeder Etappe. Nichts veröffentlichen, nichts pushen.
- Klappt ein Weg nach drei ernsthaften Versuchen nicht, nimm eine Alternative und dokumentiere das. Lass keine Funktion stillschweigend weg.

Melde dich nur in diesen Fällen, und dann mit allen offenen Punkten gesammelt:

- Ich muss etwas am Gerät tun, z. B. USB-Debugging bestätigen oder eine SDK-Lizenz annehmen.
- Etwas kostet Geld, braucht ein Konto oder löscht Daten außerhalb des Projektordners.
- Eine Kernanforderung aus Teil B ist nachweislich nicht umsetzbar.

Blockiert so ein Punkt nur einen Teil, arbeite am Rest weiter.

## 2. Start

1. Prüfe JDK, Android-SDK, Build-Tools, Platform-Tools (adb) und angeschlossenes Gerät. Installiere Fehlendes, soweit das ohne mich geht.
2. Prüfe früh die drei größten Risiken mit kleinen Prototypen auf dem Handy: Stockfish startet und antwortet auf `uci`; OpenCV lädt; ein TFLite-Modell läuft.
3. Beginne erst danach mit der eigentlichen App.

Testgerät ist mein Handy, ein Motorola Signature. Ist es nicht verbunden, nutze einen Emulator und hole den Gerätetest nach. Installiere und starte dort nur diese App. Ändere keine Einstellungen und fasse keine anderen Daten an.

## 3. Technische Festlegungen

| Thema | Entscheidung |
|---|---|
| Oberfläche | Kotlin mit Jetpack Compose, Material 3, hell und dunkel. Kein Flutter. |
| Versionen | minSdk 26, targetSdk und Bibliotheken: aktuelle stabile Versionen. |
| Schachregeln | chesslib über JitPack (`com.github.bhlangonijr:chesslib`). Keine eigene Zuglogik. |
| Engine | Offizielle stabile Stockfish-Version für Android ARMv8, eingebettet. Als `lib/arm64-v8a/libstockfish.so` verpacken, native Bibliotheken beim Installieren entpacken lassen und aus `nativeLibraryDir` starten. Aus dem Datenordner der App lässt Android das nicht zu. |
| Architektur | arm64-v8a. 32-Bit-Geräte sind nicht nötig. |
| Bretterkennung | OpenCV für Android. |
| Figurenerkennung | Nur lokal, TFLite/LiteRT, hinter einem Interface. Keine Cloud-API. |
| Sprachmodell | Keins. Alle Texte entstehen aus festen Regeln. |
| Tablebases | Weglassen. |
| Speicherung | Room, nur auf dem Gerät. `allowBackup` aus. PGN-Export über Teilen-Menü und Dateiauswahl. |
| Berechtigungen | Nur Kamera. Galerie über den Android Photo Picker, der keine Berechtigung braucht. **Keine INTERNET-Berechtigung.** |
| Sprache | Alle Texte als Ressourcen, Deutsch als Standard. Englische Ressourcendatei anlegen, Übersetzung ist nicht nötig. |
| Lizenzen | Stockfish steht unter GPL-3.0. Lizenzseite in der App, Lizenzen von Figurensätzen, Daten und Modellen in `LIZENZEN.md`. |

## 4. Verhalten, das Teil B offenlässt

**Bewertung der Züge.** Rechne Engine-Werte aus Sicht der ziehenden Seite in Gewinnprozente um:

`Gewinn% = 50 + 50 * (2 / (1 + exp(-0.00368208 * Centipawns)) - 1)`

Eigenes Matt zählt 100, gegnerisches 0. Verlust = Gewinn% vor dem Zug minus Gewinn% danach, mindestens 0.

| Bewertung | Bedingung |
|---|---|
| Bester Zug | erster Engine-Zug oder gleichwertig (Verlust unter 0,5 Punkte) |
| Guter Zug | Verlust unter 5 |
| Ungenauigkeit | 5 bis unter 10 |
| Fehler | 10 bis unter 15 |
| Patzer | ab 15 |

Ein verpasstes erzwungenes Matt wird immer erwähnt, auch wenn der Zug noch gewinnt.

**Genauigkeit.** Pro Zug `103.1668 * exp(-0.04354 * Verlust) - 3.1669`, begrenzt auf 0 bis 100. Pro Seite der Durchschnitt. In der App als eigene Berechnung kennzeichnen, die nicht mit anderen Plattformen vergleichbar ist.

**Matt-Anzeige.**
- „Matt in N“ nur zeigen, wenn die Engine ein Matt meldet. Sonst „Kein erzwungenes Matt gefunden“ plus beste Fortsetzung.
- Droht der Seite am Zug selbst das Matt, sag das klar.
- Ist die Hauptvariante kürzer als die Mattdistanz, vom Endpunkt aus weiterrechnen, bis das Matt auf dem Brett steht. Die Varianten auf Legalität prüfen.
- Standard: drei Varianten (MultiPV 3), Suchzeit einstellbar, Suche abbrechbar.

**Bilder.**
- Brettausrichtung aus Koordinaten oder Stellung ableiten, dazu ein Knopf zum Drehen.
- Rochaderechte und en passant sind aus einem Einzelbild nicht erkennbar. Rochade annehmen, wenn König und Turm auf ihren Ausgangsfeldern stehen, sichtbar machen und änderbar halten.
- Unsichere Felder farbig markieren. Stellungen mit fehlendem König oder anderen Regelverstößen nicht analysieren, sondern zur Korrektur zurückgeben.

**Mehrere Bilder.**
- Automatisch übernommen wird nur genau ein legaler Zug zwischen zwei Stellungen.
- Bei größeren Lücken bis zu drei Halbzüge weit suchen und Kandidaten vorschlagen. Ich bestätige. Darüber hinaus nur die Lücke anzeigen.
- Doppelte Bilder zusammenfassen. Beginnt die Folge nicht mit der Grundstellung, im PGN `SetUp` und `FEN` setzen.

**Partien.**
- Vor der Auswertung einmal fragen, welche Farbe ich gespielt habe (Weiß, Schwarz, beide). Fortschritt wird nur aus meinen Zügen berechnet.
- Ohne frühere Partien keinen Vergleich zeigen.
- Spielstärke der Engine als Gegner einstellbar.
- Feedbacktexte duzen. Jede Aussage muss auf einem berechneten Merkmal beruhen. Lieber eine Aussage weniger als eine geratene.

## 5. Figurenerkennung

Baue Screenshots zuerst fertig, danach Fotos echter Bretter.

- **Screenshots:** Trainingsbilder selbst erzeugen, aus frei lizenzierten Figurensätzen in vielen Brettfarben, Größen und Bildqualitäten, mit Markierungen, Pfeilen und Koordinaten. Vor der Nutzung die Lizenz jedes Satzes prüfen.
- **Fotos:** Mit offenen Datensätzen trainieren, z. B. ChessReD oder dem Datensatz von Wölflein und Arandjelović. Lizenz vorher prüfen.
- **Realistische Erwartung:** Fotos sind schwierig. Ein End-to-End-Modell las 2023 nur rund 15 Prozent der ChessReD-Testfotos vollständig richtig. Die Korrekturansicht muss deshalb schnell bedienbar sein.
- **Falls Fotos das Ziel verfehlen:** Eine Funktion „Mein Brett einlernen“ ergänzen, die das Modell mit zwei Fotos der Grundstellung an mein Brett anpasst.

**Meine Beispielbilder** liegen in `beispiele/screenshots` und `beispiele/fotos`.

- Verwende sie nur zum Messen, nie zum Training. Ausnahme sind Fotos mit `einlernen` im Dateinamen.
- Liegt eine `loesungen.csv` (Datei, FEN) dabei, gilt sie. Fehlt sie, erstelle FEN-Vorschläge durch eigenes Ansehen der Bilder und eine `pruefen.html`, die Bild und Stellung nebeneinander zeigt. Kennzeichne die Trefferquote als vorläufig, bis ich die Stellungen geprüft habe.
- Fehlen Bilder, arbeite mit erzeugten Testbildern weiter und sag deutlich, dass die Quote für echte Bilder unbekannt ist.

| Ziel | Felder richtig | Ganzes Brett richtig |
|---|---|---|
| Screenshots | 99 % | 90 % |
| Fotos | 95 % | messen und berichten |

Verfehlst du ein Ziel, versuche bis zu drei gezielte Verbesserungen. Danach weiterarbeiten und die echten Werte nennen.

## 6. Etappen

1. Brett, Regeln, FEN, Stellung einrichten, Navigation mit Varianten, Speichern
2. Stockfish, Matt-Pfade, Pfeile und Animation, Unterbrechen, Hinweise, Zug-Feedback, Spiel gegen die Engine
3. Bilderkennung für Screenshots, Korrekturansicht, Teilen-Menü; danach Kamera und Fotos
4. Mehrere Bilder zu einer Partie, PGN, Partieauswertung, Fortschritt

Schließe jede Etappe selbst ab:

- Unit-Tests und Lint laufen fehlerfrei. Tests nicht abschwächen oder überspringen, damit sie grün werden.
- Debug-APK bauen, per adb installieren, die neuen Funktionen auf dem Gerät bedienen.
- Screenshots machen und selbst ansehen: Ist etwas abgeschnitten, überlappt, unlesbar oder auf Englisch?
- Logcat auf Abstürze und Fehler prüfen. Gefundene Fehler beheben, dann weiter.

## 7. Fertig ist die App, wenn

- [ ] jeder der 11 Funktionspunkte aus Teil B auf einem Gerät oder Emulator ausprobiert wurde
- [ ] diese Fälle durch Tests abgedeckt sind: Rochade, en passant, Umwandlung, Schach, Matt, Patt; Matt in 1, 2 und 3; Stellung ohne Matt; ungültige FEN; Bildfolge vollständig, vertauscht, mit Lücke und mit mehreren möglichen Zügen
- [ ] die App im Flugmodus vollständig funktioniert und im Manifest der fertigen APK keine INTERNET-Berechtigung steht
- [ ] Drehen des Handys, Wechsel in den Hintergrund und Abbruch einer Analyse keinen Absturz und keinen Datenverlust verursachen
- [ ] `README.md` den Build beschreibt und die Debug-APK installierbar unter `lieferung/` liegt

## 8. Abschlussbericht

Eine Meldung am Ende, höchstens eine Seite:

1. Wo die APK liegt
2. Tabelle der 11 Funktionen: getestet, eingeschränkt oder fehlt
3. Gemessene Trefferquoten für Screenshots und Fotos, mit Anzahl der Bilder
4. Bekannte Schwächen
5. Was ich prüfen oder entscheiden soll, als eine gesammelte Liste

Behaupte nichts als getestet, was du nicht ausgeführt hast.

---

# Teil B: Anforderungen

Entwickle eine Android-App (APK) für interaktive Schachanalyse mit Visualisierung, Coaching und Spielauswertung. Der Nutzer lädt Bilder oder Screenshots einer Stellung oder eines ganzen Spiels hoch. Die App überträgt sie auf ein Schachbrett, zeigt die besten Wege zum Matt und begleitet den Nutzer beim Üben mit motivierendem Feedback.

Ziel:
Die App soll Schach verständlich machen und den Nutzer motivieren. Sie zeigt Züge in der Stellung, erklärt sie in Textform, lässt den Nutzer jederzeit eingreifen und wertet ganze Partien aus.

Funktionen:
1. Bild-Eingabe:
   - Einzelbild oder mehrere Bilder aus der Galerie wählen, mit der Kamera fotografieren oder einen Screenshot teilen (Share-Intent)
   - Automatische Erkennung des Schachbretts, inklusive Entzerrung bei schrägen Fotos
   - Erkennung der Figuren und Farben auf jedem Feld
   - Erkennungsergebnis als Brett anzeigen. Der Nutzer kann Figuren korrigieren, hinzufügen oder entfernen, bevor die Analyse startet
   - Zugrecht festlegen (Weiß/Schwarz), da das aus dem Bild nicht sicher ersichtlich ist
   - Bei unsicherer Erkennung eine klare Meldung anzeigen, statt still falsch zu raten
2. Mehrere Bilder eines Spiels:
   - Mehrere Bilder in beliebiger Reihenfolge hochladen. Die App sortiert sie nach Stellung und Materialstand, und der Nutzer kann die Reihenfolge korrigieren.
   - Die Züge zwischen zwei aufeinanderfolgenden Stellungen werden aus den Bildern rekonstruiert. Dabei wird nur ein legaler Zug akzeptiert, der die eine Stellung in die andere überführt.
   - Lücken (z. B. ein fehlendes Bild oder mehrere mögliche Züge) werden angezeigt. Der Nutzer wählt dann den richtigen Zug oder ergänzt das fehlende Bild.
   - Am Ende entsteht eine vollständige Partie als PGN, die gespeichert und exportiert werden kann.
3. Stellung manuell einrichten: Figuren aus einer Palette aufs Brett setzen, entfernen, Zugrecht wählen. Zusätzlich Import über FEN-Text.
4. Visualisierung der Stellung:
   - Auf Knopfdruck zeigt die App die besten Wege zum Matt von der Ausgangsstellung aus, Zug für Zug animiert auf dem Brett
   - Die Hauptvariante wird als Pfeile und Markierungen eingezeichnet, Alternativen auf Wunsch
   - Wenn kein erzwungenes Matt gefunden wird, zeigt die App die beste Fortsetzung mit Bewertung und kennzeichnet das klar
   - Alle legalen Züge der gewählten Figur werden markiert (Punkte bei leeren Feldern, Ring bei Schlagzügen). Schach, Matt, Rochade, en passant und Bauernumwandlung korrekt berücksichtigen
5. Unterbrechen und selbst spielen:
   - Die Visualisierung lässt sich jederzeit anhalten. Ab diesem Punkt zieht der Nutzer selbst.
   - Der Nutzer kann auch von einer beliebigen Stelle aus eigene Züge probieren und später zur Hauptvariante zurückkehren
6. Feedback zu jedem Zug:
   - Bewertung des Zugs (bester Zug, guter Zug, Ungenauigkeit, Fehler, Patzer), mit Engine-Bewertung
   - Textuelle Begründung in Deutsch, z. B. welche Figur angegriffen oder ungedeckt wird, ob ein Matt verpasst wurde oder warum eine Alternative besser ist
   - Die beste Alternative wird als Pfeil auf dem Brett gezeigt
   - Die Begründung stützt sich nur auf Engine-Ergebnisse und Stellungsmerkmale (Angriffe, Deckung, Materialbilanz, Königssicherheit)
7. Auswertung einer ganzen Partie:
   - Übersicht über alle Züge mit Bewertung und Genauigkeitswert pro Seite
   - Die wichtigsten Wendepunkte (größte Bewertungsänderungen) werden gezeigt und erklärt
   - Motivierendes Feedback, das stark formuliert ist, aber ehrlich bleibt:
     - Beginnt mit konkreten Stärken, z. B. gute Entwicklung, saubere Figurenkoordination oder ein gelungener Angriff
     - Benennt höchstens zwei bis drei Schwerpunkte für das Training, jeweils mit einer konkreten Übungsempfehlung
     - Vermeidet Abwertung, Spott und pauschales Lob. Fehler werden sachlich erklärt, ohne den Nutzer abzuwerten.
     - Zeigt den Fortschritt im Vergleich zu früheren Partien, wenn Daten vorhanden sind
   - Auswertung als kurze Zusammenfassung, die man teilen kann
8. Engine übernimmt auf Wunsch die Gegenseite, oder der Nutzer spielt beide Seiten.
9. Zurück- und Vorwärts-Navigation durch alle Züge mit Verzweigungen für alternative Varianten.
10. Hinweisfunktion: Auf Knopfdruck den besten Zug mit kurzer Begründung zeigen.
11. Stellungen, Partien und Varianten lokal speichern und später wieder laden.

Technische Vorgaben:
- Plattform: Android, Mindestversion Android 8.0 (API 26)
- Sprache/Framework: Kotlin mit Jetpack Compose (alternativ Flutter, falls einfacher)
- Schachregeln: Geprüfte Bibliothek verwenden (z. B. chesslib für Java/Kotlin), keine eigene Zuglogik
- Bilderkennung: Brett-Erkennung und Entzerrung mit OpenCV für Android. Figurenerkennung über ein lokales Modell (TensorFlow Lite) oder eine Cloud-Bild-API. Die Erkennung muss austauschbar gekapselt sein.
- Engine: Stockfish über eine Android-Integration oder eine eingebettete Stockfish-Binary (UCI-Protokoll). Für Matt-Pfade die Principal Variation mit Mattdistanz auswerten. Optional Endspiel-Tablebases (Syzygy).
- Textbegründungen und Motivationstexte über feste Regeln aus Engine- und Stellungsdaten erzeugen. Ein Sprachmodell ist optional und nur für die Formulierung zu verwenden, nicht für die Bewertung.
- Oberfläche auf Deutsch, Umschaltung auf Englisch vorbereiten
- Berechtigungen nur für Kamera und Galerie, keine Anmeldung, keine Werbung, Bilder und Partien bleiben lokal auf dem Gerät

Qualität und Lieferung:
- Sauberer, kommentierter Code mit klarer Trennung von UI, Schachlogik, Bilderkennung, Zugrekonstruktion, Engine und Feedback-Erzeugung
- Unit-Tests für Zugberechnung, FEN-Import, Zugrekonstruktion aus Bildfolgen, Matt-Pfad-Ausgabe und Brett-Erkennung mit Beispielbildern
- README mit Build-Anleitung und Schritten, um die APK zu erzeugen
- Am Ende eine installierbare Debug-APK