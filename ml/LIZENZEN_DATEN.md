# Lizenzen der Trainings- und Messdaten

Quelle: `lichess-org/lila`, Commit `be9e03bad3b2f87016c8da2678920d87bda676e1`, Ordner `public/piece/<satz>/`.
Geprüft an der `COPYING.md` desselben Standes. Die SVG-Dateien liegen nicht im Repo; `daten.py` lädt sie nach `/tmp/ml`.
Zugelassen: GPLv2+, GPLv3+, AGPLv3+, MIT, Apache-2.0, CC0, CC BY (verträglich mit GPL-3.0 der App).

## Verwendet

| Satz | Autor | Lizenz | Verwendung |
|---|---|---|---|
| cburnett | Colin M.L. Burnett | GPLv2+ | Training |
| chessnut | Alexis Luengas | Apache-2.0 | Training |
| mpchess | Maxime Chupin | GPLv3+ | Training |
| spatial | Maurizio Monge | MIT | Training |
| celtic | Maurizio Monge | MIT | Training |
| rhosgfx | RhosGFX | CC0 1.0 | Training |
| pixel | therealqtpi | AGPLv3+ | Training (niedriger gewichtet) |
| kiwen-suwi | neverRare | CC BY 4.0 | Training (niedrig gewichtet, abstrakte Formen) |
| firi (in COPYING.md „Firi“) | James Faure | CC BY 4.0 | Training (niedrig gewichtet, ungewöhnliche Farben) |
| merida | Armando Hernandez Marroquin | GPLv2+ | Training des ausgelieferten Modells; beim Vorgängermodell nur Messung |
| pirouetti | pirouetti | AGPLv3+ | Training des ausgelieferten Modells; beim Vorgängermodell nur Messung |
| fantasy | Maurizio Monge | MIT | Training des ausgelieferten Modells; beim Vorgängermodell nur Messung |

Namensnennung CC BY 4.0: „kiwen-suwi“ von neverRare (https://github.com/neverRare) und „Firi“ von James Faure
(https://github.com/jfaure/Firi-pieceset), Lizenz https://creativecommons.org/licenses/by/4.0/. Für das Training
wurden die Bilder gerendert und verändert (Farben, Form, Größe). Diese Nennung gehört auch in `LIZENZEN.md` der App.

## Nicht verwendet (weder Training noch Messung)

| Satz | Grund |
|---|---|
| horsey, california, caliente, maestro, fresca, cardinal, icpieces, gioco, tatiana, staunty, dubrovny, anarcandy, disguised, cooke, monarchy, xkcd, minimal-warmth, chessboart | NC-Lizenz |
| alpha, chess7, companion, leipzig | „freeware“ / nur private Nutzung |
| reillycraig, riohacha | keine Lizenz angegeben |
| shahi-ivory-brown | Lizenz verbietet Bearbeitung |
| totoy, papercut | CC BY 4.0 genannt, aber in COPYING.md unter „non-free“ geführt: ungeklärt |
| governor, kosal | in COPYING.md nicht aufgeführt: ungeklärt |
| shapes | CC BY-SA 4.0, steht nicht auf der Liste der zugelassenen Lizenzen |
| letter | AGPLv3+, zulässig, aber Buchstaben statt Figuren: weggelassen |
| mono | GPLv2+, zulässig, aber einfarbige Variante von cburnett: nicht nötig |

Brettfarben, Texturen, Markierungen, Pfeile und Stellungen sind selbst erzeugt
(Koordinaten mit der in OpenCV eingebauten Hershey-Schrift).

## Fotomodell `modell/figuren_foto.tflite` – NUR PRIVATE, NICHT KOMMERZIELLE NUTZUNG

**Vor jeder Weitergabe oder Veröffentlichung der App (GPL-3.0) muss diese Datei entfernt oder mit anderen,
passend lizenzierten Daten neu trainiert werden.** Das gilt für das Repo wie für die APK.

Trainings- und Messdaten: ChessReD / ChessReD2K (Chess Recognition Dataset; A. Masouris, J. van Gemert,
TU Delft), bezogen über 4TU.ResearchData, Lizenz laut 4TU **CC BY-NC-SA 4.0**
(https://creativecommons.org/licenses/by-nc-sa/4.0/). NC und SA sind mit GPL-3.0 nicht vereinbar. Das Modell
bleibt deshalb eine eigene, austauschbare Datei. Die Fotos selbst liegen weder im Repo noch in der APK.
Der Datensatz von Wölflein und Arandjelović (OSF) war nicht erreichbar (403) und wurde nicht verwendet.
Keine vortrainierten Gewichte.
