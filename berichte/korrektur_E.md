# Korrekturauftrag E (App-Oberfläche Teil 1)

Grundlage: pruefung_E.md. E1–E9 und die Kernstellen der kleinen Befunde am Code gegengelesen und plausibel; alle werden behoben. E23 ist neu (Chief).
Pfade ab `app/src/main/kotlin/de/schachcoach/`. Stand vor dem Ändern neu lesen: Arbeiter F hat Dateien geändert (Sprachwahl) und arbeitet noch in `bild/`, `mehrbild/`, `auswertung/`; dort nichts anfassen.
Tests: je Befund ein Robolectric-/JVM-Test mit FakeEngine (Vorlagen: `/tmp/pruefE/app/src/test/...`, Kürzel T/U/A/V). Bestehende Tests nicht abschwächen. Neue Texte in values und values-en. Regexe: `{ } [ ]` als Literale maskieren.

## Wichtig
- **E1** `ui/analyse/AnalyseViewModel.uebernimmFolge`: Bei `engineSeite == null` die ganze gewählte Folge in den Baum einfügen, dann zum Knoten von `schritt` gehen (eigener Zug wird so zur Variante). Gegen die Engine wie bisher nur die gezeigten Züge (nie gespielte Züge gehören nicht in die Partie). Gilt auch für `abHier`. Test T07: Dg7# bleibt, „Zurück zur Hauptvariante“ erscheint; Gegenfall Engine-Spiel.
- **E2** `weiter()`: Läuft eine Mattsuche (`matt != null && matt.ergebnis == null && arbeit?.isActive == true`), sofort zurückkehren, ohne abzubrechen. Test T01 (Engine-Seite während der Suche ändern: Ergebnis kommt).
- **E3** `erneutVersuchen()`: Bei `matt != null && matt.ergebnis == null` wieder `zeigeMatt()`. Test T02.
- **E4** `daten/PartienRepository.importiere`: Partie nur übernehmen, wenn sie mindestens einen Zug hat, oder ein FEN-Tag hat und fehlerfrei ist. Text mit NUL-Zeichen ganz ablehnen. Alle Einfügungen in einer Transaktion (DAO-Insert einer Liste). Nichts übernommen: Rückgabe (0, mindestens 1). Tests: Brieftext, „***“, Zufallsbytes -> 0 Einträge; FEN-Stellung ohne Zug -> 1.
- **E5** `daten/Datenbank.sichere` liefert die Zeilenzahl; bei 0 legt das Repository den Datensatz mit derselben ID neu an (Entwurf). Test T08: nach 5 neueren Entwürfen speichert „Speichern“ wirklich.
- **E6 + E12** „Zug zurücknehmen“ nur aktiv, wenn der aktuelle Knoten keine Kinder hat UND auf dem Pfad ein eigener Zug liegt (ein Zugknoten, nach dem die Engine-Seite am Zug ist; ohne `eigeneZuege`, damit es nach dem Laden gilt). Dieselbe Bedingung in `nimmZurueck()`. Tests T11a, T11b.
- **E7** `AnalyseScreen.pfeile`: Alternativpfeil nur aus `z.feedback[stand.aktuellId]`; die Karte bleibt wie bisher. Test T06.
- **E8** Hinweis-Knopf gesperrt und `hinweis()` wirkungslos, solange die Engine am Zug ist und zieht oder ziehen soll. Nach dem Hinweis im selben Job `zieheEngine()` (falls offen) und `analysiereStellung()`, außer der Nutzer hat abgebrochen. Tests T03, T04.
- **E9** Statusleisten- und Navigationssymbole folgen dem Theme der App: in `SchachTheme` (oder `MainActivity`) per SideEffect `isAppearanceLightStatusBars/NavigationBars = !dunkel`. Test A01 beide Richtungen.

## Klein
- **E10** `eingabeGesperrt` auch, solange `offenerEngineZug` gilt (bei sichtbar, ohne Engine-Fehler). Test T05.
- **E11** `offeneBewertung` wird eine geordnete Menge; `weiter()`/`hinweis()` arbeiten sie ab und entfernen erst nach Erfolg. Aktueller Knoten zuerst; gelöschte Knoten entfernen; Abbrechen der Bewertung leert sie; `zeigeMatt` leert sie nicht. Tests T12, T13.
- **E13** Editor merkt Halbzug- und Zugzähler aus Start-FEN und FEN-Import; jede Änderung von Hand setzt 0/1. „Analysieren“ und „Kopieren“ benutzen sie. Test V01.
- **E14** `ui/Navigation`: `analyseFen`/`analysePgn` während eines laufenden Öffnens ignorieren. Test U02.
- **E15** `MainActivity.nimmGeteiltes`: bei `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` nichts tun. Test A02.
- **E16** „Zuletzt bearbeitet“ = neuester `geaendert`, egal ob Entwurf oder gespeichert. Test T17.
- **E17** Suche trimmen; in Tag-Werten und Zügen suchen, nicht in Tag-Namen (im Repository filtern, ohne Groß/Klein). Test T10.
- **E18** PGN-Datei streng als UTF-8 lesen, sonst ISO-8859-1. Zu große Datei mit eigener Meldung. Test V05.
- **E19** `app/src/debug/AndroidManifest.xml`: `SelbsttestActivity` bekommt `android:permission="android.permission.DUMP"` (per adb weiter startbar); `androidx.activity.ComponentActivity` mit `tools:replace` auf `exported=false`. Prüfen am gemergten Manifest.
- **E20** `dataExtractionRules`-XML, das alle Domänen für cloud-backup und device-transfer ausschließt; `tools:ignore="DataExtractionRules"` entfernen.
- **E21** contentDescription „Stärke verringern/erhöhen“; Schachbrett fest in `LayoutDirection.Ltr`; `Bausteine.Aktion`: `verticalAlignment = CenterVertically`.
- **E22** Datum und Zahlen mit der Locale der gewählten App-Sprache statt `Locale.GERMANY`.
- **E23** `ui/analyse/AnalyseTeile.MattBereich`: `KeinMatt && abgebrochen` zeigt immer den Titel „Suche abgebrochen“, auch mit Teilvarianten (nie „Kein erzwungenes Matt gefunden“). Test mit und ohne Varianten.

## Zustand der App-Pflichten aus A und B (am Code geprüft)
| Pflicht | Stand |
|---|---|
| umsortiert, wiederholungZusammengefasst, ignorierteAuswahl | erfüllt (`MehrbildScreen`) |
| zugrechtAngenommen | erfüllt (Nachfrage je Abschnittsanfang) |
| Live-Feedback über `Nachpruefung` mit `Suchoptionen` | erfüllt |
| `vorigerSchlag` an Bewertung und Hinweis | erfüllt |
| abgebrochenes leeres Ergebnis | erfüllt; Rest siehe E23 |
| neue Textschlüssel als Ressourcen | erfüllt (Stichprobe; FeedbackTexteTest prüft Gleichstand) |
| Alternativpfeil auch bei „Bester Zug“ | erfüllt (wird gezeigt, Einschränkung E7) |
| gespeicherte Auswertung behält `taktischerGewinn`, `entwickeltOderZentrum` | erfüllt (`AuswertungsSpeicher`) |
