# Prüfung V: Modul vision und ml/

Stand: 25.12.2026, ca. 22:10 bis 23 Uhr. Geprüfte Modelle (bis zum Ende unverändert, in `ml/modell` und Assets gleich):
- `figuren_screenshot.tflite` `e37b7b377fddbcec15cd8ae754aea38dd98e0c89ed86abc1cb2b513d2efc366a`
- `figuren_foto.tflite` `97e0f3270e6a85f8151f07c89bc6afbc8a026cc14898a8fd3d928effd3d1d609`

**D trainiert noch ein Endmodell auf allen 12 Sätzen. Wird es eingesetzt, gelten die Screenshot-Werte hier nicht mehr.**

**Ausgeführt:** Code gelesen; `offline-test.sh vision` (Kopie mit 800 MB Heap): 17 Tests grün. Eigene Messkette `/tmp/pruefV/h/Lauf.kt`: `Brettfinder.finde` + `Bilderkennung.erkenne` mit den echten TFLite-Dateien, Schwelle 0,99, RGBA wie in der App. 340 selbst gezeichnete Oberflächen (`py/oberflaeche.py`, `py/serie2.py`: SVG + rsvg-convert, kein Code aus `ml/` oder `vision/testdaten`), 34 Bilder ohne normales Schachbrett, 96 Fotoläufe.
**Nicht ausgeführt:** Android, OpenCV 4.14 zur Laufzeit, Handy-Laufzeiten, echte Screenshots fremder Apps (chess.com-Figuren), Fotos eines anderen Bretts. Alle Screenshots sind gezeichnet.

Ergebnis: 0 blockierend, 5 wichtig, 8 klein.

## Eigene Messwerte

### Fotos (ChessReD2K-Test, Ende zu Ende mit FEN)
| Messung | Bilder | Felder | Bretter ohne Fehler | ≤ 1 Fehler |
|---|---|---|---|---|
| Zufallsauswahl, halbierte Fotos | 72 | 96,57 % | 56 (77,8 %) | 64 (88,9 %) |
| daraus 24, aus dem Original auf 1600 px wie in der App | 24 | 99,22 % | 18 (75,0 %) | 21 (87,5 %) |
| *G meldet (306)* | | *96,68 %* | *78,4 %* | *90,8 %* |

**G ist damit bestätigt.** 2 von 72 ohne Fund (= 128 der 158 falschen Felder). Ausrichtung 70 von 70 richtig. 27 von 30 Figurenfehlern markiert, 1,6 % der richtigen Felder mitmarkiert. Alle 70 Funde hatten Art FOTO.

### Screenshots, D's Messprogramm mit neuer Saat (4242, 40 Bretter je Satz)
| | Felder | Bretter | D meldet |
|---|---|---|---|
| bekannte Sätze | 99,98 % | 99,2 % | 99,99 / 99,4 % |
| zurückgehalten | 96,94 % | 60,8 % | 96,75 / 61,1 % |
| pirouetti | 91,25 % | 0 % | 90,79 / 0 % |

**D ist damit bestätigt.**

### Screenshots, eigene Oberflächen, ganze Kette
Ohne die Gruppen sehr klein, abgeschnitten, gedrehtes Bild und Dialog. „Felder“ ohne Lagefehler, „Bretter“ mit.
| Figuren | Bilder | Felder | besetzte Felder | Bretter fehlerfrei |
|---|---|---|---|---|
| cburnett (im Training) | 34 | 99,86 % | 99,61 % | 32 (94 %) |
| fremde Sätze gesamt | 69 | 98,91 % | 96,25 % | 45 (65 %) |
| – FreeSerif klassisch / flach | 13 / 13 | 100 / 99,88 % | 100 / 99,63 % | 13 / 12 |
| – DejaVu flach | 15 | 99,79 % | 99,28 % | 14 |
| – DejaVu klassisch | 15 | 98,44 % | 93,98 % | 4 |
| – DejaVu creme/dunkelblau | 13 | 96,39 % | 83,24 % | 2 |
| **alle** | **103** | **99,23 %** (mit Lagefehlern 99,04 %) | 97,50 % | **77 (74,8 %)** |

51 Figurenfehler, davon 46 markiert; 2,4 % der richtigen Felder mitmarkiert. Kein Brett mit Figurenfehler blieb ganz ohne Meldung.

| Gruppe | Bilder | Ergebnis |
|---|---|---|
| Handy hoch mit Statusleiste | 14 | alle gefunden, 10 Bretter richtig, 1 Lage falsch |
| Pfeile, Kreise, Punkte, Schach, Abzeichen | 14 | alle gefunden, 98,44 % Felder, 6 Bretter richtig |
| Querformat | 8 | alle gefunden, Figuren 100 %, 1 Lage falsch (gewarnt) |
| Desktop mit Minibrettern | 10 | immer das große Brett, 8 richtig |
| exakter Zuschnitt / nur Brett, 12–40 px je Feld | 6 / 6 | 12 von 12 richtig |
| schwacher Kontrast (ab Abstand 15 Graustufen) | 6 | 6 richtig |
| Lücken zwischen Feldern | 3 | 2 richtig |
| Dialog über dem Brett | 3 | gefunden, 3–5 Fehler, alle UNSICHER |
| kleines Brett auf Seite 1200×800 | 10 | nur ab 28 px je Feld (V7) |
| abgeschnitten | 8 + 64 | siehe V1 |
| ganzes Bild 180°/90° gedreht | 8 | 0 richtig (V6) |

### Bilder ohne Schachbrett (34)
Kein Fund bei Text, Tabelle, Sudoku, Kreuzworträtsel, QR-Code, App-Oberfläche, Rauschen, einfarbig und 12 Tischausschnitten aus Fotos. Fund mit Konfidenz 1,0 bei Karomustern (V11), dort immer KOENIG_FEHLT.

## Wichtig

**V1. Fehlt am Bildrand eine Reihe, wird ein verschobenes Brett gelesen**
- `Brettfinder.kt:80` (`MIN_FARBE = 0.8`), `Gitter.kt:154` (Gitter über den Bildrand hinaus verworfen), `Gitter.kt:186-212`.
- Ursache: Mit 7 echten Reihen passen 97 von 112 Nachbarpaaren = 0,866. Das liegt über 0,8. Die achte „Reihe“ ist App-Oberfläche. Durch die verschobene Farbe dreht `obenLinksHell` das Ergebnis zusätzlich um 90°.
- Messung, 64 zugeschnittene Bilder: 1 Reihe fehlt: 17 von 25 falscher Fund, 8 kein Brett. 0,3–0,5 Feld fehlt: 6 von 17 falscher Fund. 2–3 Reihen fehlen: 22 von 22 kein Brett.
- Beleg `schnitt_033` (Reihe 8 fehlt, Bauern b5/b4/g5/g4, Könige d5/g1): `SCREENSHOT;konf 0.920;ecken 40,0 … 920,880;Drehung 90;UNSICHER;1 unsicheres Feld;8/4Pp2/8/5k2/8/8/1K2Pp2/8`. Das ist eine legale, völlig falsche Stellung. 5 der 23 Fehlfunde verletzen keine Stellungsregel und markieren nur 1 Feld.
- Erwartung: kein Brett oder klare Meldung (Teil B 1). Der Drehknopf hilft nicht, er dreht nur um 180°.
- Vorschlag: Farbwechsel jeder Randreihe und Randspalte einzeln prüfen (z. B. mindestens 60 % ihrer Paare). Sonst verwerfen oder eine Meldung „Brett abgeschnitten“ setzen und die Ecken zeigen.

**V2. „Mein Brett einlernen“ nimmt Stellungen an, die keine Grundstellung sind**
- `EingelerntesBrett.kt:89-97`, Schwelle 0,2 aus G.md und `Erkennungsdienst.kt:174`.
- Ursache: geometrisches Mittel mit Untergrenze 1e-6. Zwei sicher falsche Felder ergeben noch 0,65.
- Beleg, Testfotos der 3 Partien: Zug 0: Güte 0,988 / 1,000 / 0,994. Zug 1: 0,70. Zug 4 (7–8 Felder anders): 0,31 / 0,26 / 0,27. Zug 5: 0,206 (9 Felder), 0,177, 0,205 (10 Felder). **14 Fotos mit 2–10 abweichenden Feldern angenommen.** Die Prototypen lernen dann mit falschen Klassen.
- Folge auf dem bekannten Brett klein (99,49 → 99,31 % Felder, 43 Fotos). Auf einem fremden Brett nicht messbar.
- Vorschlag: die 32 Mittelfelder getrennt prüfen (alle müssen leer sein; jeder erste Zug landet dort). Die niedrige Schwelle nur für die Figurenfelder behalten.

**V3. Das Screenshot-Ziel (99 % / 90 %) ist für unbekannte Figuren nicht erreicht**
- Eigene Bilder: 98,91 % Felder, 65 % Bretter bei fremden Sätzen; über alles 74,8 % Bretter. D's 99,99 / 99,4 % gelten nur für die 9 Trainingssätze im eigenen Generator. D.md sagt das ehrlich; der Abschlussbericht muss es auch.
- Typische Fehler: P→B, P→R, P→N, B→P. Mit Pfeilen und Kreisen auch bei cburnett Fehler (2 von 34 Brettern).
- Vorschlag: im Abschlussbericht beide Zeilen nennen und „echte Screenshots nicht gemessen“ schreiben. Nach dem Modelltausch mit `/tmp/pruefV/shots.txt` erneut messen; diese Bilder nicht zum Training nehmen.

**V4. `LIZENZEN.md` ist unvollständig**
- Beide Modelle fehlen in der Tabelle, obwohl sie in der APK liegen. Der Abschnitt „Noch zu prüfen“ ist offen.
- Die Nennung für CC BY 4.0 (kiwen-suwi von neverRare, Firi von James Faure) fehlt in `LIZENZEN.md` und in der App. `ml/LIZENZEN_DATEN.md:26` verlangt sie selbst. Die App nennt nur das Fotomodell (`strings_bild.xml:49-50`).
- Das Fotomodell (CC BY-NC-SA 4.0) liegt im selben Git-Stand und in derselben APK wie GPL-Code. Der Hinweis „vor Weitergabe entfernen“ steht nur in `ml/`; er gehört in `LIZENZEN.md` und README.
- Nach dem Endmodell ist `LIZENZEN_DATEN.md:20-22` falsch („nur Messung“ für merida, pirouetti, fantasy).
- Geprüft und richtig: die Lizenzen der 12 Sätze gegen `COPYING.md` des genannten Commits; ChessReD = CC BY-NC-SA 4.0 laut 4TU-Schnittstelle, Version 2.

**V5. Endspiel ohne Koordinaten: Lage falsch, teils ohne Warnung**
- `Bilderkennung.kt:110,120`; Warnung nur unter 0,7, also bei Wertabstand unter 3,6.
- 24 Endspiele ohne Koordinaten: 5 falsch herum, davon **3 ohne Meldung** (z. B. `8/7k/8/8/5K2/4q3/8/8`, Sicherheit 0,76; `3b4/8/7p/8/6k1/8/3K4/8`, 0,83). Dazu `handy_02` (0,70) und `schnitt_06` (0,80; Koordinaten sichtbar, aber nicht gelesen).
- Mit Koordinaten 0 von 72 Endspielen ohne Warnung falsch, 0 von 48 Mittelspielen falsch. C's „falsch ohne Warnung 0“ gilt nur für den eigenen Bildersatz.
- Vorschlag: ohne Koordinaten bei wenigen Bauern (etwa unter 6) immer AUSRICHTUNG_UNSICHER melden.

## Klein

**V6. Bild steht auf dem Kopf oder quer.** 8 Screenshots um 180°/90° gedreht: Brett gefunden, 4–28 falsche Felder, bis 16 davon unmarkiert. Immer UNSICHER und eine Königsmeldung, aber kein Hinweis auf die Ursache. Vorschlag: bei vielen unsicheren Feldern die um 90/180/270° gedrehten Kacheln probieren und die sicherste Lage nehmen.

**V7. Kleine Bretter werden nicht gefunden.** `Gitter.kt:131`: Feld mindestens 1/30 der kurzen Bildseite, Brett also mindestens 27 %. Auf 1200×800 fand er 40, 32 und 28 px je Feld, nicht 24 px und kleiner. Die Meldung KEIN_BRETT ist richtig; die Grenze steht in keinem Bericht. Vorschlag: dokumentieren, in der App „Bild zuschneiden“ raten.

**V8. Ohne Fund läuft die Suche zweimal.** `Erkennungsdienst.kt:67-69` ruft `finde` und dann `Bilderkennung.erkenne(bild)`, das wieder sucht und dafür das Screenshot-Modell lädt. Rauschbild 900×900: 8,6 s statt etwa der Hälfte. Vorschlag: leere Erkennung öffentlich anbieten.

**V9. Unbrauchbare Ecken gelten als sicher.** `Brettfinder.kt:36` setzt bei `ausEcken` fest 1,0. Vier gleiche Punkte, vier Punkte auf einer Geraden und eine einspringende Ecke liefern `konf 1.0` ohne UNSICHER und ohne Ausnahme. `EckenAnsicht` prüft es auch nicht. Vorschlag: konvexes Viereck mit Mindestfläche verlangen.

**V10. Extrem schmale Bilder werfen.** 1×5000 und 5000×1: `CvException … !dsize.empty() in function 'resize'` (`Bildtools.kt:25-28`), 16-Bit-Grau ebenso. Die App fängt das in `erkenneEintrag` ab. Nur gelesen, nicht ausgeführt: `Bildspeicher.lade` dürfte bei 1×5000 schon in `createBitmap` eine `IllegalArgumentException` werfen, die `importiere` nicht fängt. Vorschlag: Zielgröße mindestens 1 px, Ausnahme abfangen.

**V11. Andere Karomuster werden auf 8×8 beschnitten.** 9×9, 10×8, 10×10-Dame, Zielflagge und Transparenzmuster mit 40 px: Fund mit Konfidenz 1,0, weil `fortsetzungen` 3 Seiten verlangt (`Brettfinder.kt:71`). Damesteine werden als Springer gelesen, alle markiert. Wegen KOENIG_FEHLT nicht analysierbar, daher harmlos.

**V12. Einlernen nützt auf dem bekannten Brett nichts.** Echte Grundstellung (1 Foto) gelernt, 43 Fotos: Bretter fehlerfrei 39 → 35. G misst mit 2 Fotos 86 → 86 %. Kleine Stichprobe, aber kein Grund, die Funktion von sich aus anzubieten. Der Nutzen für fremde Bretter bleibt unbelegt, wie G schreibt.

**V13. Berichte und Anleitung.** `D.md:65` und `ml/README.md:57` nennen `daten.py bauen_rest`; den Befehl gibt es nicht mehr (jetzt `bauen_alle`). G meldet „Ziel 95 % erreicht“, die eigene Gegenprobe in voller Auflösung liegt bei 94,89 % (44 Fotos). Meine 24 kommen auf 99,22 %; der Wert hängt stark an einzelnen Fehlfunden.

## Geprüft und in Ordnung
- **Keine Datenlecks bei den Fotos:** 14 / 3 / 3 Partien, keine Partie und kein Bild doppelt. Nur 4 von 306 Testfotos zeigen eine Stellung, die auch im Training vorkommt. `foto_training.py` lädt den Testsatz nie, Temperatur und Mischgewichte kommen aus val. Aber: ein Brett, ein Figurensatz, dieselben Handys in allen drei Teilen.
- **Holdout-Sätze der Screenshots** kommen im ausgelieferten Modell weder in Training noch Validierung vor (`daten.py:26-30`, `training2.log`, `endlauf.sh` betrifft erst das neue Modell).
- **OpenCV:** alle 57 im Modul benutzten Methoden, Konstruktoren und Felder sind in `classes.jar` der 4.14-AAR vorhanden. 204 Bilder mit 4.6 und 4.9 gerechnet: 0 Abweichungen bei Fund und Stellung. Verhalten von 4.14 selbst bleibt offen.
- **Speicher:** 61 Durchläufe je Screenshot und Foto: RSS schwankt zwischen 191 und 290 MB, kein Anstieg. In `FotoFinder.kt:189` bleiben zwei 3×3-Mats je Versuch für den Garbage Collector liegen, unerheblich.
- **Größen:** 1×1 bis 6000×8000 und 1080×12000 ohne Absturz (außer V10), höchstens 284 MB.
- **`EingelerntesBrett`:** Formel in Python nachgerechnet, Abweichung höchstens 1,7e-7. Speichern und Laden ergibt dasselbe Ergebnis. Abgeschnittene Dateien werfen `EOFException`, die App fängt sie.
- **Koordinaten:** 117 Ablesungen in 6 Schriften und 3 Anordnungen, keine falsch.
- **Rochade:** Annahme nur bei König und Turm auf dem Ausgangsfeld, nach dem Drehen neu berechnet. Zugrecht bleibt beim Nutzer.
