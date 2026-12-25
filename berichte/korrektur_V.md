# Korrekturauftrag V (vision, ml-Doku)

Grundlage: pruefung_V.md, V1/V2/V5/V8/V9 am Code bestätigt. Grundsatz: lieber „kein Brett“ oder „Ausrichtung unsicher“ als still falsch.
Modelle sind noch die geprüften (SHA `e37b…` / `97e0…`). `/tmp/pruefV` nur zum Messen, nie zum Training. Vorher/nachher messen (G-Testfotos, eigene Testbilder, `/tmp/pruefV`), Zahlen in den Bericht. Keine Änderungen in `app/`.

## Arbeiter G: `vision/src/main/kotlin/de/schachcoach/vision/`

### V1 (wichtig) Abgeschnittenes Brett
- Zusätzlich zum Gesamtwert (`Gitter.farbwechsel` ≥ 0,8) jede Randreihe und Randspalte einzeln prüfen: die 7 Paare entlang der Linie plus die 8 Paare zur inneren Nachbarlinie, mindestens 9 von 15 (60 %). Sonst Kandidat verwerfen, vor der Wahl des besten Gitters.
- Die Prüfung gilt für jeden Weg aus `finde`: auch für das `FotoFinder`-Ergebnis mit achsenparallelen Ecken (sonst liefert der Foto-Weg dasselbe verschobene Brett). Für perspektivische Fotos nur, wenn die G-Testfotos dadurch keinen Fund verlieren; sonst dort Konfidenz unter 0,75 setzen (ergibt UNSICHER). `ausEcken` bleibt ungeprüft.
- Schwelle nur ändern, wenn Messwerte es verlangen, und dann begründen. Kein neuer `Meldung`-Wert; Ergebnis ist KEIN_BRETT.
- Test: erzeugte Bretter mit 0,3 / 0,5 / 1 fehlenden Reihe/Spalte an jeder der vier Seiten, mit App-Oberfläche auf der Gegenseite: kein Fund. Gegenprobe: vollständige Bretter mit Pfeilen, Markierungen, voller Randreihe weiterhin gefunden. Ziel auf den 64 Schnittbildern: 0 Funde mit falscher Stellung; Rest einzeln nennen.

### V5 (wichtig) Ausrichtung
- `Bilderkennung.erkenne`, Quelle STELLUNG (keine Koordinaten): AUSRICHTUNG_UNSICHER, wenn weniger als 6 Bauern erkannt sind ODER die Sicherheit unter 0,85 liegt; die zurückgegebene `ausrichtungSicherheit` dann höchstens 0,6. Koordinaten-Fall unverändert.
- Test: `8/7k/8/8/5K2/4q3/8/8`, `3b4/8/7p/8/6k1/8/3K4/8` ohne Koordinaten melden unsicher; Grundstellung und typisches Mittelspiel nicht. Ziel: 0 falsch ohne Warnung auf den 24 Endspielen und `handy_02`, `schnitt_06`.

### V2 (wichtig) Einlernen nur mit Grundstellung
- `EingelerntesBrett.lageGrundstellung`: je Lage zusätzlich verlangen, dass alle 32 Mittelfelder (Reihen 3–6) als „leer“ erkannt werden (argmax 0); sonst Güte 0 für diese Lage. Signatur bleibt, `app` braucht keine Änderung; die Schwelle 0,2 gilt weiter für den Rest.
- Test: Grundstellung angenommen; nach e4 oder Sf3 (synthetische Softmax) abgelehnt. Messen, wie viele echte Grundstellungsfotos der 3 Testpartien noch angenommen werden.

### Klein
- **V6:** Ab 8 unsicheren Feldern zusätzlich AUSRICHTUNG_UNSICHER. Kein Durchprobieren der Drehungen; im Bericht als Schwäche (gedrehte Bilder).
- **V8:** Leere KEIN_BRETT-Erkennung öffentlich anbieten (`Bilderkennung.keinBrett()`, ohne Erkenner).
- **V9:** `Brettfinder.eckenGueltig(ecken)` (konvexes Viereck, Mindestfläche); `ausEcken` liefert bei ungültigen Ecken Konfidenz 0,0 statt 1,0. Test: gleiche Punkte, kollinear, einspringend.
- **V10:** `Bildtools.verkleinere`: Zielgröße je Kante mindestens 1 px. Test 1×5000 und 5000×1.
- **V7, V13:** In Bericht/`ml/README.md` die Mindestgröße (Brett etwa 27 % der kurzen Seite) nennen; `bauen_rest` durch `bauen_alle` ersetzen (`ml/README.md`, `D.md`); G.md: eigene Gegenprobe 94,89 % neben „Ziel erreicht“.
- **V3:** Berichte nennen beide Zeilen (Trainingssätze 99,99 / 99,4 %; fremde Sätze 98,91 % Felder / 65 % Bretter) und „echte Screenshots nicht gemessen“. Nach Einbau eines Endmodells neu mit `/tmp/pruefV/shots.txt` messen und `ml/LIZENZEN_DATEN.md` (merida, pirouetti, fantasy nicht mehr „nur Messung“) sowie `LIZENZEN.md` anpassen.
- **V11 bewusst lassen:** Andere Karomuster führen zu KOENIG_FEHLT und werden nicht analysiert.
- **V12 bewusst lassen:** Nutzen des Einlernens unbelegt; so im Bericht, die App bietet es nicht von sich aus an.

## Für Arbeiter F (`app/`)
- **V5 Mehrbild:** `mehrbild/MehrbildScreen` Stellungskarte zeigt „prüfen“ nur bei unsicheren Feldern. Auch bei AUSRICHTUNG_UNSICHER und UNSICHER einen Hinweis zeigen (bei Ausrichtung mit dem Grund). Test.
- **V1:** `meldung_kein_brett` um „Ist das Brett vollständig im Bild? Sonst zuschneiden oder Ecken setzen.“ ergänzen (de, en); deckt auch V7.
- **V8:** `Erkennungsdienst.erkenne`: ohne Fund `Bilderkennung.keinBrett()` statt zweiter Suche.
- **V9:** `EckenAnsicht` übernimmt nur Ecken, für die `eckenGueltig` gilt, sonst Hinweis.
- **V10:** `Bildspeicher.lade`: Kantenlängen mindestens 1; `importiere` fängt `IllegalArgumentException`.
- **V4-Rest:** Lizenzseite der App nennt neverRare (kiwen-suwi) und James Faure (Firi), CC BY 4.0 mit Link und „verändert“.
- **V12:** prüfen, dass „Mein Brett einlernen“ nirgends von selbst angeboten wird.

## V4 Gegenprüfung `LIZENZEN.md`
Beide Modelle, CC-BY-Namensnennung und der Weitergabe-Vorbehalt stehen drin; „Noch zu prüfen“ ist weg. Offen: Nennung in der App (F, oben), derselbe Vorbehalt im README (Leiter), `LIZENZEN_DATEN.md` nach Modelltausch.
