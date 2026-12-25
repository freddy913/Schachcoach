package de.schachcoach.vision

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * "Mein Brett einlernen": Prototypen je Klasse aus den Merkmalen des Foto-CNN (Fotos der Grundstellung),
 * gemischt mit dessen Softmax. Reine Rechnung, kein Training auf dem Geraet.
 *
 * [prototypen]: 13 Vektoren (Laenge 1) in Klassenreihenfolge; null, wenn die Klasse nie vorkam.
 */
class EingelerntesBrett private constructor(private val prototypen: Array<FloatArray?>) {

    /**
     * Mischt je Feld die Modellwahrscheinlichkeit mit der Aehnlichkeit zu den Prototypen:
     * (1 - [anteil]) * p + [anteil] * softmax(cos / [temperatur]).
     */
    fun mische(
        softmax: Array<FloatArray>,
        merkmale: Array<FloatArray>,
        anteil: Float = ANTEIL,
        temperatur: Float = TEMPERATUR,
    ): Array<FloatArray> {
        require(softmax.size == merkmale.size) { "gleich viele Felder noetig" }
        return Array(softmax.size) { i ->
            val f = normiert(merkmale[i])
            val aehnlich = FloatArray(KLASSEN) { c ->
                val p = prototypen[c]
                if (p == null) Float.NEGATIVE_INFINITY else {
                    require(p.size == f.size) { "Merkmalslaenge passt nicht zum eingelernten Brett" }
                    var s = 0f
                    for (j in f.indices) s += f[j] * p[j]
                    s / temperatur
                }
            }
            val groesste = aehnlich.maxOf { it }
            val e = FloatArray(KLASSEN) { exp(aehnlich[it] - groesste) }
            val summe = e.sum()
            FloatArray(KLASSEN) { c -> (1 - anteil) * softmax[i][c] + anteil * e[c] / summe }
        }
    }

    fun serialisiere(): ByteArray {
        val aus = ByteArrayOutputStream()
        DataOutputStream(aus).use { d ->
            d.writeInt(KENNUNG)
            d.writeInt(prototypen.first { it != null }!!.size)
            for (p in prototypen) {
                d.writeBoolean(p != null)
                p?.forEach { d.writeFloat(it) }
            }
        }
        return aus.toByteArray()
    }

    companion object {
        const val KLASSEN = 13
        const val ANTEIL = 0.7f
        const val TEMPERATUR = 0.05f
        private const val KENNUNG = 0x53434231 // "SCB1"

        /** Klassen der Grundstellung in FEN-Reihenfolge (0 = a8). */
        val GRUNDSTELLUNG: IntArray = IntArray(64) { i ->
            val offizier = intArrayOf(4, 2, 3, 5, 6, 3, 2, 4)
            when (i / 8) {
                0 -> offizier[i % 8] + 6
                1 -> 7
                6 -> 1
                7 -> offizier[i % 8]
                else -> 0
            }
        }

        /** Grundstellung im Bildraster, wenn das Raster um [drehung] Grad gedreht werden muss, um a8 oben links zu haben. */
        fun grundstellungImBild(drehung: Int): IntArray =
            dreheFelder(GRUNDSTELLUNG.toList(), Math.floorMod(360 - drehung, 360)).toIntArray()

        /**
         * Lage eines Grundstellungsfotos: die Drehung (0/90/180/270), unter der die Modellausgabe
         * (Bildreihenfolge) am besten zur Grundstellung passt. Rueckgabe: (Drehung, mittlere
         * Wahrscheinlichkeit der Sollklasse, geometrisch); kleine Werte (< 0,2) -> keine Grundstellung.
         * Die Guete ist 0, sobald eines der 32 Mittelfelder nicht als leer erkannt wird (nach jedem ersten
         * Zug steht dort eine Figur, was der Mittelwert allein kaum merkt).
         */
        fun lageGrundstellung(softmax: Array<FloatArray>): Pair<Int, Double> {
            require(softmax.size == 64)
            return listOf(0, 90, 180, 270).map { d ->
                val soll = grundstellungImBild(d)
                val mitteLeer = (0 until 64).all { i -> soll[i] != 0 || softmax[i].indices.maxByOrNull { softmax[i][it] } == 0 }
                var s = 0.0
                for (i in 0 until 64) s += ln(max(softmax[i][soll[i]].toDouble(), 1e-6))
                d to if (mitteLeer) exp(s / 64) else 0.0
            }.maxByOrNull { it.second }!!
        }

        /**
         * Bildet die Prototypen. [merkmale] und [klassen] laufen parallel ueber alle Felder aller
         * Einlernfotos (z. B. 128 Eintraege bei zwei Fotos).
         */
        fun lerne(merkmale: List<FloatArray>, klassen: List<Int>): EingelerntesBrett {
            require(merkmale.size == klassen.size && merkmale.isNotEmpty())
            val summen = arrayOfNulls<FloatArray>(KLASSEN)
            for ((f, c) in merkmale.zip(klassen)) {
                require(c in 0 until KLASSEN)
                val s = summen[c] ?: FloatArray(f.size).also { summen[c] = it }
                val n = normiert(f)
                for (j in n.indices) s[j] += n[j]
            }
            return EingelerntesBrett(Array(KLASSEN) { c -> summen[c]?.let { normiert(it) } })
        }

        fun lade(daten: ByteArray): EingelerntesBrett {
            DataInputStream(ByteArrayInputStream(daten)).use { d ->
                require(d.readInt() == KENNUNG) { "kein eingelerntes Brett" }
                val n = d.readInt()
                require(n in 1..4096)
                val p = Array(KLASSEN) { if (d.readBoolean()) FloatArray(n) { d.readFloat() } else null }
                return EingelerntesBrett(p)
            }
        }

        private fun normiert(v: FloatArray): FloatArray {
            var q = 0f
            for (x in v) q += x * x
            val l = sqrt(q)
            return if (l < 1e-9f) v.copyOf() else FloatArray(v.size) { v[it] / l }
        }
    }
}
