# Korrekturauftrag B (core: engine, feedback, auswertung)

Grundlage: pruefung_B.md, Befunde 1–12 und 14–17 am Code bestätigt bzw. plausibel. Grundsatz: lieber eine Aussage weniger als eine falsche.
Pfade relativ zu `core/src/main/kotlin/de/schachcoach/core/`. Teil A §4 (Einstufungstabelle, Formeln) bleibt unverändert.
Die Regex `PLATZHALTER` in `feedback/Textquelle.kt` ist von Arbeiter A für ICU maskiert (`\\}`): nicht zurückändern, neue Regexe ebenso, danach `tools/icu_pruefung.py` laufen lassen.
Tests: je Befund ein Test (positiv und negativ), bei Textregeln ohne Engine oder mit Fake-Engine. Bestehende Tests nicht abschwächen; wo eine neue Regel Testdaten verlangt (neue Felder), nur die Testdaten ergänzen und im Bericht nennen.
Neue `ZugBewertung`-Felder mit Standardwerten. Geänderte/neue Textschlüssel im Bericht auflisten (App-Ressourcen).

## Blockierend

### 1 Schachgebote: beheben
- Hilfsfunktion „fremdes Schach“: Nach dem Zug steht der gegnerische König im Schach und nicht ausschließlich durch die gezogene Figur (Abzug, Doppelschach, Rochadeturm).
- Gibt der Zug Schach (egal wie): kein `*.rettet`, kein `alternative.sicher`.
- Bei fremdem Schach zusätzlich kein `schlag`, `zurueckschlagen*`, `fesselung`, `gabel`, `entwicklung`, `zentrum`, `umwandlung`. `Merkmale.gabelZiele` liefert leer, wenn die nicht ziehende Partei durch eine andere Figur als `von` im Schach steht (gilt damit auch für `gabel.erlaubt`).
- Tests: Byrne–Fischer 16...Rfe8+ und Napoleon 13...Nf3+ ohne `rettet`; Alternative 15.Lxf7+ aus dem Bericht ohne `alternative.sicher`; ein Abzugsschach ohne `schlag`; Springergabel mit Schach (bestehender Test c7) bleibt.

### 2 Zurückschlagen: beheben
- `netto > zurueck`: `*.schlag`. `netto == zurueck`: `*.zurueckschlagen` mit neuem Text „Du schlägst {figur:akk} zurück.“ / „Der Zug schlägt {figur:akk} zurück.“
- Zusatz „… und stellst damit das Material wieder her“ als eigener Schlüssel `*.zurueckschlagen_ausgleich`, nur wenn `bilanz(nach) - tauschwert(nach, to) == 0` und `haengende(nach, seite)` leer (nicht null).
- `netto < zurueck`: keine Aussage (wie bisher).
- Tests: 4.Lxg2 aus dem Bericht ergibt `gut.schlag`; 24.bxc3 ohne „wieder her“; ausgeglichener Rückschlag mit „wieder her“.

### 3 Falsches Feld: beheben
- Umwandlungszug: kein `rettet`.
- Rochade: Steht die bedrohte Figur auf dem Rochadeturm-Feld, das neue Turmfeld nennen (h→f, a→d).
- en passant: Opferfeld = Linie von `to`, Reihe von `from`.
- Tests: die drei FENs aus dem Bericht.

### 4 „Taktische Gelegenheit“: beheben
- Neues Feld `ZugBewertung.taktischerGewinn: Boolean = false`, in `bewerte` gesetzt nur wenn alles gilt: gespielter Zug ist `varianten[0]`; mindestens 2 Varianten und Gewinn%(v1) − Gewinn%(v2) ≥ 10; kein Rückschlag auf dem Feld des vorigen Schlags; `materialfolge(nach, antwortPv, seite, vorher.bilanz(seite))` liefert diff ≥ 2 (null = false).
- `staerke.taktik` verlangt `sauber`, `taktischerGewinn` und eines der TAKTIK-Merkmale.
- Tests: Fake-Analysen für 2...dxc4, 4.Lxc4, 5...dxe5 ohne Stärke; Damengewinn durch Gabel mit klarem Vorsprung mit Stärke.

### 5 Dame früh: beheben
- Zusätzlich mindestens zwei eigene Springer/Läufer auf ihren Ausgangsfeldern verlangen. Test: `3rk3/ppp3pp/8/8/8/8/PPP3PP/3QK3 w - - 0 1` Dd3 ohne Aussage.

## Wichtig

### 6 Verpasstes Matt: beheben
- `bewerte`: Führt `vor.varianten` den gespielten Zug selbst mit Matt > 0, ist es nicht verpasst (ggf. `matt.laenger` mit diesem Wert, `wNach` bleibt für die Verlustrechnung wie bisher).
- Würde sonst `mattVerpasst` oder `matt.laenger` entstehen, die Stellung nach dem Zug einmal länger nachsuchen (multiPv=1, zeitMs = max(4×Standard, 3000)). Als öffentliche suspend-Funktion in core (z. B. `Nachpruefung.bewerte(engine, …)`), die `PartieAuswerter` benutzt und die die App auch für Live-Feedback nehmen muss. Abbruch wie bei der übrigen Suche. Der Zwischenspeicher darf kurze und lange Suche nicht verwechseln.
- Text immer neutral: „{zug} hätte ein erzwungenes Matt in {n|Zug|Zügen} eingeleitet.“ (ohne „Du hattest …“).
- Tests mit Fake-Engine: Matt erst in langer Suche -> kein `matt.verpasst`, kein Schwerpunkt; gespielter Zug als Matt in MultiPV -> ebenso; auch lange ohne Matt -> `matt.verpasst`.

### 7 Bester Zug und verpasstes Matt: beheben, Einstufung bewusst lassen
- Einstufung bleibt nach Teil A §4 (dort verbindlich), kein Herabstufen.
- Bei `mattVerpasst != null` oder `matt.laenger` immer eine `alternative` (Pfeil) liefern, auch bei BESTER. `warum` dann nur `idee.matt` bzw. `idee.matt_gegeben`, kein `alternative.etwas_besser`.
- `staerke.beste_zuege` zählt Züge mit `mattVerpasst` nicht.
- Test: 31.Qxe8-Fall (Fake) hat Pfeil Txb7.

### 8 Schnelleres Matt: beheben
- `d = mattNachSpielerzug - (mattVor - 1)` (bzw. Wert aus `vor.varianten` minus mattVor, wenn der Zug dort mit Matt steht). `matt.laenger` nur bei d ≥ 2.
- Text: „Mit {zug} wäre das Matt {d|Zug|Züge} früher gekommen.“
- Tests: d=0, 1 ohne Aussage; d=2 mit.

### 9 Lob in entschiedener Stellung: beheben
- „Offen“ = 10 ≤ gewinnVorher ≤ 95. Serie: nicht offene Züge brechen die Serie. `beste_zuege`, `einzelner_zug`: nur offene Züge; Text „Bei {n} von {gesamt} Zügen in noch offener Stellung hast du den besten Zug gefunden.“
- `eroeffnung`: nur wenn die betrachteten Anfangszüge alle offen sind. `keine_patzer`: nur wenn kein eigener Zug gewinnVorher < 10 hatte.
- Test: Verlustpartie mit 13 „sauberen“ Zügen bei 3 % ergibt keine der vier Stärken.

### 10 Schwerpunkt Material: beheben
- `"fesselung.eigene"` in `art()` bei MATERIAL streichen. Test aus dem Bericht.

### 11 Schwerpunkt Eröffnung: beheben
- Feld `ZugBewertung.entwickeltOderZentrum: Boolean = false`: Leichtfigur verlässt Ausgangsfeld, Rochade, oder Zielfeld d4/e4/d5/e5. Dann keine Zuordnung EROEFFNUNG über `idee.*` (`dame_frueh` bleibt).
- Test: 5...Be7 aus dem Bericht.

### 12 beenden() beim Start: beheben
- `UciEngine`: Generationszähler oder Merker; `beenden()` zerstört auch eine Verbindung im Handshake; `bereit()` prüft nach `starte()` und nach dem Handshake, verwirft den Prozess und wirft `EngineFehler`. Zugriff synchronisiert (auch das Fenster zwischen `starte()` und dem Merken). Spätere Aufrufe starten neu.
- Test mit Fake-`ProzessStarter`, dessen Handshake blockiert: Aufruf endet mit `EngineFehler`, Prozess zerstört, nächster Aufruf läuft.

## Klein

- **13 beheben (nur KDoc):** `analysiere`/`MattErgebnis.KeinMatt`: `varianten.isEmpty() && abgebrochen` heißt „abgebrochen“, nicht „kein Matt“; `Hinweisgeber` null ebenso nicht „Partie zu Ende“. Im Bericht als Pflicht für den App-Arbeiter nennen. Keine API-Änderung.
- **14 beheben:** `staerke.keine` ohne den zweiten Satz.
- **15 beheben:** „Figuren decken: Bei {n|Zug|Zügen} blieb danach eine Figur unzureichend gedeckt.“
- **16 beheben:** Enthält die Folge für `material.verlust` eine Umwandlung (beliebige Seite) oder ist der gespielte Zug eine, die Aussage weglassen.
- **17 beheben:** Kein `alternative.sicher`, wenn die Alternative mattsetzt. „etwas genauer“ bei verpasstem Matt entfällt durch 7.
- **18 bewusst lassen:** Fehlende Begründungen sind nach Teil A §4 gewollt („lieber eine Aussage weniger“); neue Textregeln wären neue Fehlerquellen. Als bekannte Schwäche in den Abschlussbericht.
