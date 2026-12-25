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
        val ergebnis = stand.tags["Result"]?.takeIf { it in ERGEBNISSE }
            ?: stand.status(stand.hauptvariante().last().id).ergebnis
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

    private val TOKEN = Regex(
        """(?m)^%.*$""" +
            """|\[\s*(\w+)\s+"((?:\\.|[^"\\\r\n])*)"\s*]""" + // 1,2: Tag
            """|\{([^}]*)}?""" +                                 // 3: Klammerkommentar
            """|;([^\n]*)""" +                                   // 4: Zeilenkommentar
            """|([()])""" +                                      // 5: Variante
            """|\$(\d+)""" +                                     // 6: NAG
            """|(1-0|0-1|1/2-1/2|\*)""" +                        // 7: Ergebnis
            """|\d+\s*\.+|\.+""" +                               // Zugnummer
            """|([^\s{}();$.*]+(?:\.p\.)?)"""                    // 8: Zug
    )

    private val ZEICHEN = mapOf("!" to 1, "?" to 2, "!!" to 3, "??" to 4, "!?" to 5, "?!" to 6)

    fun import(text: String): List<PgnPartie> {
        val partien = mutableListOf<PgnPartie>()
        var leser = Leser()
        for (m in TOKEN.findAll(text.removePrefix("\uFEFF"))) {
            val g = m.groups
            when {
                g[1] != null -> {
                    if (leser.zuegeBegonnen) { partien += leser.abschluss(); leser = Leser() }
                    leser.tags[g[1]!!.value] = g[2]!!.value.replace(Regex("""\\(.)"""), "$1")
                }
                g[3] != null -> leser.kommentar(g[3]!!.value)
                g[4] != null -> leser.kommentar(g[4]!!.value)
                g[5] != null -> leser.klammer(g[5]!!.value == "(")
                g[6] != null -> leser.nag(g[6]!!.value.toIntOrNull())
                g[7] != null -> {
                    // Ergebnis in einer Variante beendet die Partie nicht
                    if (leser.tiefe == 0) {
                        if (leser.tags["Result"] == null) leser.tags["Result"] = g[7]!!.value
                        partien += leser.abschluss(); leser = Leser()
                    }
                }
                g[8] != null -> leser.zug(g[8]!!.value)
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
        val tiefe get() = stapel.size

        private fun baum(): Zugbaum? {
            if (baum == null && !kaputt) {
                try {
                    val fen = tags["FEN"]
                    baum = if (fen == null) Zugbaum() else Zugbaum(fen)
                    tags.filterKeys { it != "FEN" && it != "SetUp" }.forEach { baum!!.setzeTag(it.key, it.value) }
                } catch (e: IllegalArgumentException) {
                    kaputt = true
                    fehler += e.message ?: "Ungültige FEN"
                }
            }
            return baum
        }

        fun kommentar(text: String) {
            zuegeBegonnen = true
            val b = baum() ?: return
            if (fehler.isNotEmpty()) return
            if (variantenAnfang) vorKommentar = "$vorKommentar $text"
            else b.setzeKommentar(b.aktuell.id, "${b.aktuell.kommentar} $text")
        }

        fun nag(n: Int?) {
            val b = baum() ?: return
            if (n != null && fehler.isEmpty() && b.aktuell.zug != null && !variantenAnfang)
                b.setzeNags(b.aktuell.id, b.aktuell.nags + n)
        }

        fun klammer(auf: Boolean) {
            zuegeBegonnen = true
            val b = baum() ?: return
            if (fehler.isNotEmpty()) return
            if (auf) {
                if (b.aktuell.zug == null) { fehler += "Variante ohne Zug davor"; return }
                stapel.addLast(b.aktuell.id)
                b.zurueck()
                variantenAnfang = true
            } else {
                if (stapel.isEmpty()) { fehler += "Klammer ohne Anfang"; return }
                b.gehZu(stapel.removeLast())
                variantenAnfang = false
                vorKommentar = ""
            }
        }

        fun zug(wort: String) {
            zuegeBegonnen = true
            val b = baum() ?: return
            if (fehler.isNotEmpty()) return
            val zeichen = wort.takeLastWhile { it == '!' || it == '?' }
            val san = wort.dropLast(zeichen.length)
            if (san.isEmpty()) { ZEICHEN[zeichen]?.let { nag(it) }; return }
            if (san == "e.p.") return
            val k = b.ziehSan(san)
            if (k == null) {
                fehler += "Illegaler oder unlesbarer Zug \"$wort\" nach \"${b.aktuell.san}\" in ${b.aktuell.fen}"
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
            if (fehler.isEmpty() && stapel.isNotEmpty()) fehler += "Variante nicht geschlossen"
            b?.zumAnfang()
            return PgnPartie(b, fehler.toList())
        }
    }
}
