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

A: behoben laut Arbeiter A, noch nicht geprüft; Gradle-Bau steht aus. `feedback/Textquelle.kt` (Paket von B) wurde laut korrektur_A.md in einer Zeile maskiert.

Offen ausserhalb der Befunde: PGN/Regex noch nie auf Android ausgeführt (A1 erst nach Gerät/Emulator als geprüft führen).
App-Pflichten aus B: Live-Feedback über die Nachprüfung (B6); leeres abgebrochenes Ergebnis nicht als „kein Matt“/„Ende“ zeigen (B13); neue Textschlüssel als Ressourcen.

B: B1–B17 behoben laut Arbeiter B (B13 nur KDoc), B18 bewusst gelassen; 110 Tests grün, Gegenprüfung 26 Partien: 0 Aussagen am Brett falsch; noch nicht unabhängig geprüft. App-Pflichten stehen in B.md („Pflichten für den App-Arbeiter“), neu: vorigerSchlag auch an den Hinweis geben.
