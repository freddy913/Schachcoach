# Schlussprüfung (Runde F1–F23, V1–V13, E-Reste; Stichprobe A und B)

Stand: Commit `331df44`, 25.12.2026, Diff gegen `a7a2697`. Pfade ab `app/src/main/kotlin/de/schachcoach/`, wenn nicht anders angegeben.

**Ergebnis: 0 blockierend im Code, 1 wichtig, 7 klein. Offen für die Abgabe: `STAND.md`, APK in `lieferung/`, Vorbehalt in der README, Gerätetest.**

**Ausgeführt:** `offline-test.sh core` (160 Tests grün, echtes Stockfish) und `vision` (25 grün); `tools/icu_pruefung.py` (20 Muster, 0 Fehler); eigene Proben `/tmp/pruefS/src/Schluss.kt`, Ausgabe `/tmp/pruefS/schluss.log`; 3 reale Partien (300 ms) und 5 neu erzeugte Schwachspieler-Partien (100 ms) gegen ein python-chess-Orakel; 340 Bilder aus `/tmp/pruefV` mit den Modellen aus den Assets neu gemessen.
**Nur gelesen:** alles unter `app/`. App-Tests habe ich nicht gestartet (kein Gradle); „greift“ heißt dort: am Code nachvollzogen.
**Nicht geprüft:** Gerät, Emulator, echtes Teilen, LiteRT/OpenCV auf Android, Lint, die neue Fotomessung aus G.md.

## Befunde

### Wichtig

**S1. Neu durch F9: Ein ungelesenes Bild wird durch bloßes Antippen von „Schwarz“ als leeres Brett „fertig“ und nie gelesen**
- `mehrbild/MehrbildViewModel.kt`, `aendere`: `if (neu.fen != alt.fen) neu = neu.copy(status = FERTIG)`. Die Ausnahme für `OFFEN` ist entfallen, und das Zugrecht steckt in der FEN.
- Beleg: `mitZugrecht(BLACK)` auf dem leeren Entwurf ergibt `8/8/8/8/8/8/8/8 b - - 0 1` (ausgeführt), also ungleich `… w …`. Die Folgen sind am Code gelesen.
- Ablauf: Lesen abbrechen, ungelesenes Bild über „Korrigieren“ öffnen, „Schwarz“ wählen, übernehmen, „Weiter lesen“. `lies()` überspringt das Bild. Es landet mit „Stellung ungültig“ unter „nicht verwendet“ und sperrt das Speichern nicht mehr. Die Partie kann ohne dieses Bild als fertig gelten.
- Kein Datenverlust, über „Ecken anpassen“ rettbar. Seltener Weg, aber still.
- Vorschlag (eine Zeile): `neu.platzierung != alt.platzierung` statt `neu.fen != alt.fen`. Test: `OFFEN` + `mitZugrecht(BLACK)` bleibt `OFFEN`, das Zugrecht bleibt erhalten (`BildEintrag.mit` übernimmt es schon).

### Klein

- **S2. F10 ist nicht ganz erledigt.** Weg Gespeichert → Auswertung → „Stellung ansehen“ → Partie ändern → Zurück: Die Auswertung liegt noch im Stapel und zeigt die alten Züge. `AuswertungViewModel.lade()` läuft nur in `init`. Der Weg aus der Analyse heraus ist durch F4 behoben. In `chief.md` steht F10 als erledigt.
- **S3. Zurück nach „Stellung ansehen“ führt nicht mehr zur Auswertung**, wenn diese aus der Analyse geöffnet wurde (Folge von F4, `ui/Navigation.kt`, `popUpTo(ANALYSE) inclusive`): Stapel danach `start, analyse`. Wer mehrere Wendepunkte ansieht, muss die Auswertung jedes Mal neu öffnen. Das Ergebnis ist gespeichert, es geht nichts verloren. Genauso verschwindet ein Bild-Schirm, der über einer älteren Analyse lag.
- **S4. `singleTask` und Kamera/Bildauswahl.** Bekanntes Android-Verhalten, hier nicht ausgeführt: Verlässt man die Kamera mit Home und tippt das App-Symbol an, kann Android die Kamera schließen; die Aufnahme gilt dann als abgebrochen. Am Gerät ansehen. Für F2 bleibt `singleTask` richtig.
- **S5. Abbruch beim Umschalten im Mehrbild setzt `angehalten = true`** (`abbrechen()` gilt für alles). Danach räumt `bereinige` nicht mehr auf; der Hinweis aus F8 kann bis zum nächsten Hinzufügen stehen bleiben.
- **S6. Fortschritt bleibt stehen (nur nach Prozessende).** War ein Bild zur Korrektur offen, liest `init` im Hintergrund weiter. `setzeFoto`/`setzeEcken` brechen das ab, setzen `erkennt` aber nicht zurück. Nach „Übernehmen“ steht die Leseanzeige, bis man „Abbrechen“ tippt. Schon vor dieser Runde so.
- **S7. V1 verwirft auch brauchbare Bilder.** Fehlen 0,3–0,5 Feld am Rand, kommt jetzt KEIN_BRETT. Von 64 Schnittbildern waren vorher 11 richtig und 23 falsch, jetzt ist keines gefunden. Richtige Abwägung, gehört zu den bekannten Schwächen.
- **S8. Berichte veraltet.** `G.md` sagt „Kein neues Endmodell in den Assets“; das Endmodell `28938424…` liegt aber darin. V3 in `chief.md` („Neulauf erst nach Modelltausch“) ist mit der Messung unten erledigt.

## Offen für die Abgabe (Leiter)
- `STAND.md` fehlt (AUFTRAG Zeile 12), `lieferung/` ist leer (Zeile 134; der Bau läuft).
- `README.md` nennt den Vorbehalt zum Fotomodell (CC BY-NC-SA, nicht weitergeben) nicht; `LIZENZEN.md` und die App tun es.
- `beispiele/` fehlt. Die Trefferquote auf echten Screenshots des Nutzers ist unbekannt und muss im Abschlussbericht so stehen.
- Nur am Gerät/Emulator zu klären: PGN/Regex (A1; die ICU-Prüfung am Rechner ist grün), Turm-Symbol (E24), Teilen bei laufender App (F2), 16-KB-Seiten, arm64-APK.

Sonst habe ich in `chief.md` nichts Blockierendes oder Wichtiges gefunden, das offen geblieben ist.

## Korrektur → greift?

| Korrektur | Greift | Grundlage |
|---|---|---|
| F1 Auswertung beginnt neu | ja | gelesen: Cache je FEN + Optionen, auch für die lange Nachsuche; Bildschirm bleibt an. Nach Prozessende von vorn |
| F2 geteilter Bildordner | ja | gelesen: `bild`/`mehrbild` nur einmal im Stapel, Rückfrage vor Ersetzen; echtes Teilen offen, S4 |
| F3 nie gespielte Züge | ja | gelesen: ganze Folge nur ohne Vorzüge und bei Matt; sonst eigener Zug vor dem Rest |
| F4 zwei Analysen | ja | gelesen; Folge S3 |
| F5 Rochaderecht | ja | gelesen; abgewählte Rechte bleiben aus |
| F6 Umschalten löscht Korrekturen | ja | gelesen: Rückfrage; bei Abbruch gilt der alte Eintrag |
| F7 doppelt gespeichert | ja | gelesen: aktualisiert nur, wenn der Datensatz unverändert ist |
| F8 alte Zugwahl | ja | gelesen; Rest S5 |
| F9 Handeingabe überschrieben | ja | gelesen; **neuer Fehler S1** |
| F10 | teilweise | S2 |
| F11–F16, F18–F20, F22 | ja | gelesen |
| F17 Datumssprache | ja | gelesen |
| F21, F23 | bewusst gelassen | |
| V1 abgeschnittenes Brett | ja | gemessen: 72 Schnittbilder, 1 Fund (0,15 Feld fehlt), um 180° gedreht und gewarnt; vorher 40 Funde. Rest S7 |
| V2 Einlernen | ja | gelesen: jedes nicht leere Mittelfeld ergibt Güte 0; Fotomessung aus G.md nicht wiederholt |
| V3 Screenshot-Quote | gemessen | siehe unten |
| V4 Lizenzen | teilweise | README fehlt |
| V5 Lage ohne Warnung falsch | ja | gemessen: 0 von 340 (vorher 12). Preis: 56 statt 24 Warnungen bei richtiger Lage |
| V6–V10 | ja | gelesen, vision-Tests grün |
| E14, E17-Rest, E22 | ja | gelesen (über F4, deutsche Suche, F17) |

### Neumessung mit dem ausgelieferten Modell
Dieselben 103 gezeichneten Bilder wie in `pruefung_V.md`, diese Figuren waren außer cburnett nicht im Training:

| | Felder | Bretter fehlerfrei |
|---|---|---|
| alle 103 | 99,5 % (vorher 99,04) | 88 = 85 % (vorher 77 = 75 %) |
| davon cburnett (28) | 99,83 % | 26 (unverändert) |
| davon fremde Figuren (75) | 99,40 % (vorher 98,75) | 62 = 83 % (vorher 51) |

Das neue Modell ist auf diesen Bildern besser, das Ziel 90 % ganze Bretter bleibt verfehlt. „DejaVu klassisch“ weiter 1 von 6 Brettern in der eigenen Gruppe. 7 von 20 Figurenfehlern sind nicht einzeln markiert, aber kein fehlerhaftes Brett blieb ganz ohne Meldung. Echte Screenshots sind nicht gemessen. (Aufteilung nach Figurensatz über alle Gruppen, daher andere Teilmengen als in `pruefung_V.md`.)

## Stichprobe A und B

| Punkt | Greift | Beleg |
|---|---|---|
| A2 Lücke Bc4 Nf6 Bb5 | ja | 4 Kandidaten, darunter `Bc4 Nf6 Bb5`; danach `a6`, `Ba4`, `b5` automatisch; mit Wahl vollständig, auch ohne Sortieren |
| A3 Stellungswiederholung | ja | richtig geordnet: `… 5. Nf3 Ra8` vollständig. Gemischt fehlt `Ra8` weiter, jetzt mit Hinweis `wiederholungZusammengefasst` |
| Dreifache Wiederholung | ja | Status Remis, PGN `1/2-1/2` |
| A4 Ergebnis-Tag | ja | Qxf7# nach Laden: `1-0`; Matt gelöscht und `d3`: `*`; Aufgabe `0-1` bleibt, nach Weiterspielen `*` |
| B1 „in Sicherheit“ | ja | 16...Rfe8+, 13...Nf3+ und Alternative Lxf7+ ohne diese Aussage |
| B2 „Material wieder her“ | ja | 4.Lxg2 „schlägst die Dame … mehr, als du hergibst“; 24.bxc3 ohne „wieder her“ |
| B4 Taktiklob | ja | angenommenes Damengambit: kein Lob mehr für dxc4 und Lxc4 |
| Breite Probe B | ja | 8 Partien, 33 `gut.rettet`, 32 `idee.rettet`, 18 `alternative.sicher`, 5 „wieder her“: Orakel findet 0 falsche. Kleine Stichprobe; vor der Korrektur waren es 35 von 178 `gut.rettet` |
