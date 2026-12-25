package de.schachcoach.vision

import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.min

/**
 * Ergebnis einer Erkennung. [klassen] und [konfidenzen] in FEN-Reihenfolge (Index 0 = a8, 63 = h1).
 * [drehung] = Grad im Uhrzeigersinn, um die das Bildraster gedreht wurde.
 * Bei KEIN_BRETT sind die Listen leer und [fen] null.
 */
data class Erkennung(
    val klassen: List<Int>,
    val konfidenzen: List<Double>,
    val unsichereFelder: List<Int>,
    val fen: String?,
    val drehung: Int,
    val ausrichtungSicherheit: Double,
    val ausrichtungQuelle: AusrichtungQuelle,
    val meldungen: Set<Meldung>,
    val rochade: String,
    val ecken: List<Point>,
    val art: Art?,
    val brettKonfidenz: Double,
    val amZug: SeiteAmZug = SeiteAmZug.VOM_NUTZER_FESTZULEGEN,
) {
    /** Knopf "Brett drehen": Ergebnis um [grad] weiterdrehen (Standard 180). */
    fun gedreht(grad: Int = 180): Erkennung {
        if (klassen.isEmpty()) return this
        val k = dreheFelder(klassen, grad)
        val c = dreheFelder(konfidenzen, grad)
        val markiert = dreheFelder(List(64) { it in unsichereFelder }, grad)
        val u = markiert.indices.filter { markiert[it] }
        val m = (meldungen - REGEL_MELDUNGEN - Meldung.AUSRICHTUNG_UNSICHER) + Bilderkennung.pruefe(k)
        return copy(
            klassen = k, konfidenzen = c, unsichereFelder = u, fen = Bilderkennung.fen(k),
            drehung = Math.floorMod(drehung + grad, 360), ausrichtungSicherheit = 1.0,
            ausrichtungQuelle = AusrichtungQuelle.NUTZER, meldungen = m, rochade = Bilderkennung.rochade(k),
        )
    }

    private companion object {
        val REGEL_MELDUNGEN = setOf(Meldung.KOENIG_FEHLT, Meldung.ZWEI_KOENIGE, Meldung.BAUER_AUF_GRUNDREIHE)
    }
}

/** Fasst Brettfinder und Figurenerkenner zusammen. */
class Bilderkennung(
    private val finder: Brettfinder,
    private val erkenner: FigurenErkenner,
    private val schwelle: Double = 0.8,
    private val randzuschnitt: Double = 0.0,
    /** Optional: Modell fuer Fotos, bekommt die 64x96-Ausschnitte aus [Kacheln.foto]. */
    private val fotoErkenner: FigurenErkenner? = null,
) {
    fun erkenne(bild: Mat): Erkennung {
        val fund = finder.finde(bild) ?: return keinBrett()
        return try { erkenne(bild, fund) } finally { fund.gibFrei() }
    }

    /** Mit vom Nutzer gezogenen Ecken. */
    fun erkenne(bild: Mat, ecken: List<Point>): Erkennung {
        val fund = finder.ausEcken(bild, ecken)
        return try { erkenne(bild, fund) } finally { fund.gibFrei() }
    }

    /**
     * Mit vorhandenem Fund; der Fund bleibt Eigentum des Aufrufers. [istFoto]: Foto-Modell verwenden
     * (Standard: nach Art des Fundes; bei Kamerabildern true setzen, auch wenn senkrecht fotografiert).
     */
    fun erkenne(bild: Mat, fund: Brettfund, istFoto: Boolean = fund.art == Art.FOTO): Erkennung {
        val modell = fotoErkenner?.takeIf { istFoto }
        val kacheln = if (modell != null) Kacheln.foto(bild, fund) else Kacheln.zerlege(fund.brett, randzuschnitt)
        val p = try { (modell ?: erkenner).klassifiziere(kacheln) } finally { kacheln.forEach { it.release() } }
        require(p.size == 64 && p.all { it.size == 13 }) { "Erkenner muss 64x13 liefern" }
        val roh = List(64) { i -> p[i].indices.maxByOrNull { p[i][it] }!! }
        val sicher = List(64) { p[it][roh[it]].toDouble() }

        // 1. Farbwechsel: oben-links muss hell sein, sonst liegt das Brett quer
        val basis = if (obenLinksHell(fund.brett)) 0 else 90
        // 2. Koordinaten, 3. Stellung
        val rgb = Bildtools.nachRgb(bild)
        val (arbeit, k) = Bildtools.verkleinere(rgb, 1600)
        val mitRand = Bildtools.entzerre(arbeit, fund.ecken.map { Point(it.x * k, it.y * k) }, 512, Ausrichtung.RAND)
        rgb.release()
        arbeit.release()
        if (basis == 90) Core.rotate(mitRand, mitRand, Core.ROTATE_90_CLOCKWISE)
        val koord = Ausrichtung.ausKoordinaten(mitRand)
        mitRand.release()

        val gedreht = dreheFelder(roh, basis)
        val w0 = Ausrichtung.stellungsWert(gedreht)
        val w180 = Ausrichtung.stellungsWert(dreheFelder(gedreht, 180))
        val stellung = if (w180 > w0) 180 else 0
        val differenz = abs(w0 - w180)
        val extra: Int
        val sicherheit: Double
        val quelle: AusrichtungQuelle
        var ungewiss = false
        if (koord != null) {
            extra = koord
            // Widerspruch mit deutlicher Stellung: Sicherheit senken
            sicherheit = if (koord != stellung && differenz > 5) 0.6 else 0.97
            quelle = AusrichtungQuelle.KOORDINATEN
        } else {
            extra = stellung
            // Wenige Bauern oder schwacher Abstand: die Stellung sagt kaum etwas ueber die Blickrichtung
            val roheSicherheit = 0.5 + 0.45 * min(1.0, differenz / 8)
            ungewiss = roh.count { it == 1 || it == 7 } < MIN_BAUERN || roheSicherheit < 0.85
            sicherheit = if (ungewiss) min(roheSicherheit, 0.6) else roheSicherheit
            quelle = AusrichtungQuelle.STELLUNG
        }
        val drehung = (basis + extra) % 360
        val klassen = dreheFelder(roh, drehung)
        val konf = dreheFelder(sicher, drehung)
        val unsicher = konf.indices.filter { konf[it] < schwelle }
        val meldungen = LinkedHashSet<Meldung>()
        meldungen += pruefe(klassen)
        if (unsicher.isNotEmpty() || fund.konfidenz < 0.75) meldungen += Meldung.UNSICHER
        // viele unsichere Felder deuten auch auf ein gedreht aufgenommenes Bild hin
        if (ungewiss || sicherheit < 0.7 || unsicher.size >= VIELE_UNSICHER) meldungen += Meldung.AUSRICHTUNG_UNSICHER
        return Erkennung(
            klassen, konf, unsicher, fen(klassen), drehung, sicherheit, quelle, meldungen,
            rochade(klassen), fund.ecken, fund.art, fund.konfidenz,
        )
    }

    private fun obenLinksHell(brett: Mat): Boolean {
        val grau = Mat()
        Imgproc.cvtColor(brett, grau, Imgproc.COLOR_RGB2GRAY)
        var diff = 0.0
        for (i in 0 until 64) {
            val x = i % 8 * 64
            val y = i / 8 * 64
            // Mittelwert zweier schmaler Seitenstreifen
            var m = 0.0
            for (r in listOf(Rect(x + 3, y + 20, 7, 24), Rect(x + 54, y + 20, 7, 24))) {
                val t = grau.submat(r)
                m += Core.mean(t).`val`[0]
                t.release()
            }
            diff += if ((i / 8 + i % 8) % 2 == 0) m else -m
        }
        grau.release()
        return diff >= 0
    }

    companion object {
        private const val MIN_BAUERN = 6
        private const val VIELE_UNSICHER = 8
        private const val ZEICHEN = " PNBRQKpnbrqk"

        /** Leeres Ergebnis (KEIN_BRETT), wenn [Brettfinder.finde] nichts liefert; braucht kein Modell. */
        fun keinBrett() = Erkennung(
            emptyList(), emptyList(), emptyList(), null, 0, 0.0, AusrichtungQuelle.STELLUNG,
            setOf(Meldung.KEIN_BRETT), "-", emptyList(), null, 0.0,
        )

        /** Platzierungsteil der FEN aus 64 Klassen in FEN-Reihenfolge. */
        fun fen(klassen: List<Int>): String = klassen.chunked(8).joinToString("/") { reihe ->
            val s = StringBuilder()
            var leer = 0
            for (k in reihe) {
                if (k == 0) leer++ else {
                    if (leer > 0) s.append(leer)
                    leer = 0
                    s.append(ZEICHEN[k])
                }
            }
            if (leer > 0) s.append(leer)
            s.toString()
        }

        fun pruefe(klassen: List<Int>): Set<Meldung> {
            val m = LinkedHashSet<Meldung>()
            val wk = klassen.count { it == 6 }
            val sk = klassen.count { it == 12 }
            if (wk == 0 || sk == 0) m += Meldung.KOENIG_FEHLT
            if (wk > 1 || sk > 1) m += Meldung.ZWEI_KOENIGE
            if (klassen.indices.any { (it < 8 || it >= 56) && (klassen[it] == 1 || klassen[it] == 7) }) {
                m += Meldung.BAUER_AUF_GRUNDREIHE
            }
            return m
        }

        /** Rochadeannahme: Koenig und Turm auf den Ausgangsfeldern. */
        fun rochade(klassen: List<Int>): String {
            val s = StringBuilder()
            if (klassen[60] == 6) {
                if (klassen[63] == 4) s.append('K')
                if (klassen[56] == 4) s.append('Q')
            }
            if (klassen[4] == 12) {
                if (klassen[7] == 10) s.append('k')
                if (klassen[0] == 10) s.append('q')
            }
            return if (s.isEmpty()) "-" else s.toString()
        }
    }
}
