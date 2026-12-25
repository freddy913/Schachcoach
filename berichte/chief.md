# Chief: Befundliste

Status: offen (Auftrag erteilt) / behoben (Arbeiter meldet) / geprüft / bewusst gelassen

| Befund | Schwere | Entscheidung | Status | Kurz |
|---|---|---|---|---|
| A1 | blockierend | beheben | behoben | PGN-Regex ungültig auf Android |
| A2 | wichtig | beheben | behoben | Kandidatentiefe 2 und 3 |
| A3 | wichtig | beheben | behoben | Sortieren zerstört richtige Reihenfolge |
| A4 | wichtig | beheben | behoben | PGN-Ergebnis veraltet |
| A5 | wichtig | beheben | behoben | Fremd-PGN bricht früh ab |
| A6 | klein | beheben | behoben | Rochaderechte nach Lücke |
| A7 | klein | beheben | behoben | FEN nicht normiert |
| A8 | klein | beheben | behoben | Vorkommentar nach Befördern |
| A9 | klein | beheben | behoben | NAG-Liste veränderbar |
| A10 | klein | beheben | behoben | Angenommenes Zugrecht unsichtbar |
| B1 | blockierend | beheben | behoben | „In Sicherheit“ bei Schachgebot |
| B2 | blockierend | beheben | behoben | „Material wieder her“ falsch |
| B3 | blockierend | beheben | behoben | Falsches Feld (Umwandlung, Rochade, e.p.) |
| B4 | blockierend | beheben | behoben | Taktiklob für Alltagszüge |
| B5 | blockierend | beheben | behoben | Dame früh ohne Leichtfiguren |
| B6 | wichtig | beheben | behoben | Verpasstes Matt falsch gemeldet |
| B7 | wichtig | Pfeil ja, Einstufung bleibt (Teil A §4) | behoben | Bester Zug + verpasstes Matt |
| B8 | wichtig | beheben | behoben | Schnelleres Matt mit gleicher Zahl |
| B9 | wichtig | beheben | behoben | Lob in entschiedener Stellung |
| B10 | wichtig | beheben | behoben | Material ohne Verlust |
| B11 | wichtig | beheben | behoben | Eröffnungsschwerpunkt für Entwicklungszug |
| B12 | wichtig | beheben | behoben | beenden() beim Start |
| B13 | klein | nur KDoc, App muss prüfen | behoben | Sofortiges stopp() leer |
| B14 | klein | beheben | behoben | Verweis ins Leere |
| B15 | klein | beheben | behoben | Missverständlicher Text |
| B16 | klein | beheben | behoben | Umwandlung als Materialverlust |
| B17 | klein | beheben | behoben | Überflüssig nach Matt |
| B18 | klein | bewusst lassen | bewusst gelassen | Begründung fehlt oft |
| E1 | wichtig | beheben | behoben | Mattlinie geht beim Abweichen verloren |
| E2 | wichtig | beheben | behoben | Mattsuche hängt bei „Wer spielt?“ |
| E3 | wichtig | beheben | behoben | „Erneut“ startet Mattsuche nicht |
| E4 | wichtig | beheben | behoben | Import erzeugt leere Partien |
| E5 | wichtig | beheben | behoben | Speichern ohne Datensatz |
| E6 | wichtig | beheben | behoben | Zurücknehmen löscht Rest der Partie |
| E7 | wichtig | beheben | behoben | Alternativpfeil bleibt stehen |
| E8 | wichtig | beheben | behoben | Hinweis hält Engine-Spiel an |
| E9 | wichtig | beheben | behoben | Statusleiste falsches Thema |
| E10 | klein | beheben | behoben | Für die Engine ziehen |
| E11 | klein | beheben | behoben | Feedback fällt aus |
| E12 | klein | beheben | behoben | Zurücknehmen ohne eigenen Zug |
| E13 | klein | beheben | behoben | FEN-Zähler verloren |
| E14 | klein | beheben | behoben | Doppeltipp Analysieren |
| E15 | klein | beheben | behoben | Alter Teilen-Intent |
| E16 | klein | beheben | behoben | Zuletzt bearbeitet |
| E17 | klein | beheben | behoben | Suche |
| E18 | klein | beheben | behoben | ISO-8859-1 |
| E19 | klein | beheben | behoben | Exportierte Testkomponenten |
| E20 | klein | beheben | behoben | dataExtractionRules |
| E21 | klein | beheben | behoben | Barrierefreiheit/RTL/Symbole |
| E22 | klein | beheben | behoben | Deutsche Formate |
| E23 | klein | beheben | behoben | Abgebrochene Mattsuche meldet „kein Matt“ (Chief) |
| E24 | wichtig | beheben | behoben | Schwarzer Turm zerrissen (Emulator): Pfade absolut; Sichtprüfung am Emulator offen |

A: behoben laut Arbeiter A, noch nicht geprüft; Gradle-Bau steht aus. `feedback/Textquelle.kt` (Paket von B) wurde laut korrektur_A.md in einer Zeile maskiert.

Offen ausserhalb der Befunde: PGN/Regex noch nie auf Android ausgeführt (A1 erst nach Gerät/Emulator als geprüft führen).
App-Pflichten aus B: Live-Feedback über die Nachprüfung (B6); leeres abgebrochenes Ergebnis nicht als „kein Matt“/„Ende“ zeigen (B13); neue Textschlüssel als Ressourcen.

B: B1–B17 behoben laut Arbeiter B (B13 nur KDoc), B18 bewusst gelassen; 110 Tests grün, Gegenprüfung 26 Partien: 0 Aussagen am Brett falsch; noch nicht unabhängig geprüft. App-Pflichten stehen in B.md („Pflichten für den App-Arbeiter“), neu: vorigerSchlag auch an den Hinweis geben.

E: App-Pflichten aus A und B am Code erfüllt (Tabelle in korrektur_E.md; Rest E23).
Offen für den Leiter: ENTSCHEIDUNGEN.md, STAND.md, README, lieferung/; Lizenzen der Trainingsdaten in LIZENZEN.md; Endbau arm64-v8a ohne -PemulatorAbi und APK-Inhalt prüfen; am Gerät `adb shell getconf PAGE_SIZE` (16-KB-Risiko Stockfish); Gerät/Emulator-Bedienung; F-Änderungen an E-Dateien (Sprachwahl) und bild/mehrbild/auswertung noch ungeprüft.
