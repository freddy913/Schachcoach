package de.schachcoach.core.schach

/** Eine gelesene Partie. baum ist null, wenn die Start-FEN unbrauchbar ist; fehler ist leer, wenn alles gelesen wurde. */
data class PgnPartie(val baum: Zugbaum?, val fehler: List<String>)

/** PGN mit Varianten, Kommentaren und NAGs. Auch das Speicherformat (Room). */
object Pgn {

    private val PFLICHT = listOf("Event", "Site", "Date", "Round", "White", "Black", "Result")
    private val ERGEBNISSE = setOf("1-0", "0-1", "1/2-1/2", "*")

    fun export(baum: Zugbaum): String = export(baum.stand)

    fun export(partien: List<Zugbaum>): String = partien.joinToString("\n") { export(it) }

    fun export(stand: ZugbaumStand): String {
        // das Brett geht vor; der Tag zählt nur ohne Brettende (z. B. Aufgabe)
        val ergebnis = stand.status(stand.hauptvariante().last().id).ergebnis.takeIf { it != "*" }
            ?: stand.tags["Result"]?.takeIf { it in ERGEBNISSE } ?: "*"
        val tags = LinkedHashMap<String, String>()
        for (n in PFLICHT) tags[n] = stand.tags[n] ?: if (n == "Date") "????.??.??" else "?"
        tags["Result"] = ergebnis
        if (stand.startFen != GRUNDSTELLUNG_FEN) {
            tags["SetUp"] = "1"
            tags["FEN"] = stand.startFen
        }
        for ((n, w) in stand.tags) if (n !in tags && n != "SetUp" && n != "FEN") tags[n] = w

        val sb = StringBuilder()
        for ((n, w) in tags) sb.append("[$n \"${w.replace("\\", "\\\\").replace("\"", "\\\"")}\"]\n")
        sb.append('\n')

        val worte = mutableListOf<String>()
        kommentar(stand.wurzel.kommentar, worte)
        linie(stand, stand.wurzel, worte)
        worte += ergebnis
        // Umbruch nach höchstens 80 Zeichen, nur an Wortgrenzen
        var spalte = 0
        for (w in worte) {
            if (spalte > 0 && spalte + 1 + w.length > 80) {
                sb.append('\n'); spalte = 0
            } else if (spalte > 0) {
                sb.append(' '); spalte++
            }
            // ein "%" am Zeilenanfang würde die Zeile ausblenden
            if (spalte == 0 && w.startsWith("%")) { sb.append(' '); spalte++ }
            sb.append(w)
            spalte += w.length
        }
        sb.append('\n')
        return sb.toString()
    }

    private fun kommentar(text: String, worte: MutableList<String>) {
        if (text.isNotEmpty()) worte += "{$text}".split(' ')
    }

    /** Schreibt alles nach [von]: Hauptfortsetzung, dahinter die Nebenvarianten. */
    private fun linie(stand: ZugbaumStand, von: Knoten, worte: MutableList<String>) {
        var eltern = von
        var nummerNoetig = true
        while (eltern.kinder.isNotEmpty()) {
            val haupt = stand.knoten.getValue(eltern.kinder[0])
            zug(eltern, haupt, nummerNoetig, worte)
            nummerNoetig = haupt.kommentar.isNotEmpty()
            for (id in eltern.kinder.drop(1)) {
                val v = stand.knoten.getValue(id)
                worte += "("
                zug(eltern, v, true, worte)
                // Fortsetzung der Variante; nach Kommentar braucht Schwarz wieder die Nummer
                linie(stand, v, worte)
                worte += ")"
                nummerNoetig = true
            }
            eltern = haupt
        }
    }

    private fun zug(eltern: Knoten, k: Knoten, nummerNoetig: Boolean, worte: MutableList<String>) {
        kommentar(k.vorKommentar, worte)
        val teile = eltern.fen.split(' ')
        val weiss = teile[1] == "w"
        if (weiss) worte += "${teile[5]}."
        else if (nummerNoetig || k.vorKommentar.isNotEmpty()) worte += "${teile[5]}..."
        worte += k.san
        k.nags.forEach { worte += "\$$it" }
        kommentar(k.kommentar, worte)
    }

    // --- Import ---

    // Android (ICU) verlangt maskierte { } ] auch dort, wo die Desktop-JVM sie duldet
    private val TOKEN = Regex(
        """(?m)^%.*$""" +
            """|\[\s*([\w-]+)\s+"((?:\\.|[^"\\\r\n])*)"\s*\]""" +                     // 1,2: Tag
            """|\[[ \t]*([\w-]+)[ \t]+"([^\r\n]*)"[ \t]*\][ \t]*(?=[\r\n]|\z)""" +   // 3,4: Tag mit nackten "
            """|^[ \t]*\[[^\r\n]*|\[[^\]\r\n]*\]""" +                                 // unlesbare [...]-Zeile
            """|\{([^\}]*)\}?""" +                                                        // 5: Klammerkommentar
            """|;([^\n]*)""" +                                                              // 6: Zeilenkommentar
            """|([()])""" +                                                                 // 7: Variante
            """|\$(\d+)""" +                                                                // 8: NAG
            """|(1-0|0-1|1/2-1/2|\*)""" +                                                   // 9: Ergebnis
            """|\d+\s*\.+|\.+""" +                                                          // Zugnummer
            """|([^\s\{\}();$.*]+(?:\.p\.)?)"""                                               // 10: Zug
    )

    /** Zeichen ohne Bedeutung für den Baum: Nummer ohne Punkt, Neuerung, Stellungsurteil. */
    private val UEBERGEHEN = setOf("N", "=", "+=", "=+", "+/-", "-/+", "+-", "-+")

    private val ZEICHEN = mapOf("!" to 1, "?" to 2, "!!" to 3, "??" to 4, "!?" to 5, "?!" to 6)

    fun import(text: String): List<PgnPartie> {
        val partien = mutableListOf<PgnPartie>()
        var leser = Leser()
        for (m in TOKEN.findAll(text.removePrefix("\uFEFF"))) {
            val g = m.groups
            val name = g[1] ?: g[3]
            when {
                name != null -> {
                    if (leser.zuegeBegonnen) { partien += leser.abschluss(); leser = Leser() }
                    leser.tags[name.value] = (g[2] ?: g[4])!!.value.replace(Regex("""\\(.)"""), "$1")
                }
                g[5] != null -> leser.kommentar(g[5]!!.value)
                g[6] != null -> leser.kommentar(g[6]!!.value)
                g[7] != null -> leser.klammer(g[7]!!.value == "(")
                g[8] != null -> leser.nag(g[8]!!.value.toIntOrNull())
                g[9] != null -> {
                    // Ergebnis in einer Variante beendet die Partie nicht
                    if (leser.tiefe == 0) {
                        if (leser.tags["Result"] == null) leser.tags["Result"] = g[9]!!.value
                        partien += leser.abschluss(); leser = Leser()
                    }
                }
                g[10] != null -> leser.zug(g[10]!!.value)
            }
        }
        if (leser.tags.isNotEmpty() || leser.zuegeBegonnen) partien += leser.abschluss()
        return partien
    }

    private class Leser {
        val tags = LinkedHashMap<String, String>()
        var zuegeBegonnen = false
        private var baum: Zugbaum? = null
        private var kaputt = false
        private val fehler = mutableListOf<String>()
        private val stapel = ArrayDeque<Int>()
        private var variantenAnfang = false
        private var vorKommentar = ""
        /** Kommentar vor dem ersten Zug. */
        private var vorab = ""
        /** Fehler in der Hauptlinie: Rest der Partie verwerfen. */
        private var abgebrochen = false
        /** > 0: defekte Variante wird bis zu ihrer schließenden Klammer übergangen. */
        private var ueberspringen = 0
        val tiefe get() = stapel.size
        private val stumm get() = abgebrochen || ueberspringen > 0

        private fun baum(): Zugbaum? {
            if (baum == null && !kaputt) {
                try {
                    val fen = tags["FEN"]
                    val b = if (fen == null) Zugbaum() else Zugbaum(fen)
                    // "Result" erst am Ende, sonst würde ihn jeder Zug wieder entfernen
                    tags.filterKeys { it != "FEN" && it != "SetUp" && it != "Result" }.forEach { b.setzeTag(it.key, it.value) }
                    b.setzeKommentar(0, vorab)
                    baum = b
                } catch (e: IllegalArgumentException) {
                    kaputt = true
                    fehler += e.message ?: "Ungültige FEN"
                }
            }
            return baum
        }

        fun kommentar(text: String) {
            // vor dem ersten Zug noch keine Partie beginnen: es können Tags folgen
            if (!zuegeBegonnen) { vorab = "$vorab $text"; return }
            val b = baum() ?: return
            if (stumm) return
            if (variantenAnfang) vorKommentar = "$vorKommentar $text"
            else b.setzeKommentar(b.aktuell.id, "${b.aktuell.kommentar} $text")
        }

        fun nag(n: Int?) {
            val b = baum() ?: return
            if (n != null && !stumm && b.aktuell.zug != null && !variantenAnfang)
                b.setzeNags(b.aktuell.id, b.aktuell.nags + n)
        }

        fun klammer(auf: Boolean) {
            zuegeBegonnen = true
            val b = baum() ?: return
            if (abgebrochen) return
            if (ueberspringen > 0) {
                ueberspringen += if (auf) 1 else -1
                if (ueberspringen == 0) verlasseVariante(b)
                return
            }
            if (auf) {
                stapel.addLast(b.aktuell.id)
                if (b.aktuell.zug == null) fehler("Variante ohne Zug davor")
                else {
                    b.zurueck()
                    variantenAnfang = true
                }
            } else if (stapel.isEmpty()) fehler("Klammer ohne Anfang")
            else verlasseVariante(b)
        }

        private fun verlasseVariante(b: Zugbaum) {
            b.gehZu(stapel.removeLast())
            variantenAnfang = false
            vorKommentar = ""
        }

        private fun fehler(text: String) {
            fehler += text
            if (stapel.isEmpty()) abgebrochen = true else ueberspringen = 1
        }

        fun zug(wort: String) {
            val zeichen = wort.takeLastWhile { it == '!' || it == '?' }
            val san = wort.dropLast(zeichen.length)
            if (san in UEBERGEHEN || san == "e.p." || (san.isNotEmpty() && san.all { it.isDigit() })) return
            if (san.isEmpty()) { ZEICHEN[zeichen]?.let { nag(it) }; return }
            zuegeBegonnen = true
            val b = baum() ?: return
            if (stumm) return
            val k = b.ziehSan(san)
            if (k == null) {
                fehler("Illegaler oder unlesbarer Zug \"$wort\" nach \"${b.aktuell.san}\" in ${b.aktuell.fen}")
                return
            }
            ZEICHEN[zeichen]?.let { nag(it) }
            if (variantenAnfang) {
                if (vorKommentar.isNotEmpty()) b.setzeVorKommentar(k.id, vorKommentar)
                variantenAnfang = false
                vorKommentar = ""
            }
        }

        fun abschluss(): PgnPartie {
            val b = baum()
            if (!abgebrochen && (stapel.isNotEmpty() || ueberspringen > 0)) fehler += "Variante nicht geschlossen"
            tags["Result"]?.let { b?.setzeTag("Result", it) }
            b?.zumAnfang()
            return PgnPartie(b, fehler.toList())
        }
    }
}
