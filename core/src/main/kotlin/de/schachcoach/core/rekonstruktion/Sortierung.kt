package de.schachcoach.core.rekonstruktion

import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.move.MoveGenerator
import de.schachcoach.core.schach.Stellungsentwurf

/**
 * Ordnet ungeordnete Stellungen. 1) Kanten "genau ein legaler Halbzug", 2) daraus Ketten mit
 * abwechselndem Zugrecht, 3) Ketten nach Nähe und Fortschritt aneinanderhängen, 4) lokale Suche über
 * die Gesamtkosten (nötig, weil rückgängig machbare Züge Kanten in beide Richtungen erzeugen).
 * Polynomiell mit kleinem Aufwand je Schritt; bei Abbruch gilt der bisherige Stand.
 */
internal object Sortierung {

    private class Merkmal(val platzierung: String) {
        val e = Stellungsentwurf.vonFen(platzierung)!!
        val anzahl = IntArray(2)
        val bauern = IntArray(2)
        val bauernweg = IntArray(2)
        var entwickelt = 0
        val start = platzierung == GRUND.platzierung()

        init {
            for ((feld, p) in e.felder) {
                val s = p.pieceSide.ordinal
                anzahl[s]++
                if (p.pieceType == PieceType.PAWN) {
                    bauern[s]++
                    bauernweg[s] += if (p.pieceSide == Side.WHITE) feld.rank.ordinal - 1 else 6 - feld.rank.ordinal
                }
            }
            entwickelt = GRUND.felder.count { (f, p) -> p.pieceType != PieceType.PAWN && e.felder[f] != p }
        }

        /** Grobes Maß für den Partiefortschritt; Material und Bauernzüge sind unumkehrbar. */
        val fortschritt = (32 - anzahl[0] - anzahl[1]) * 100 + (bauernweg[0] + bauernweg[1]) * 20 + entwickelt * 5

        /** Kann b später als diese Stellung sein? */
        fun kannFolgen(b: Merkmal) = !b.start && (0..1).all {
            b.anzahl[it] <= anzahl[it] && b.bauern[it] <= bauern[it] &&
                (b.bauern[it] < bauern[it] || b.bauernweg[it] >= bauernweg[it])
        }

        /** Untere Schranke für die Halbzüge bis b. */
        fun abstand(b: Merkmal): Int {
            val n = IntArray(2)
            for ((f, p) in b.e.felder) if (e.felder[f] != p) n[p.pieceSide.ordinal]++
            return 2 * maxOf(n[0], n[1]) - if (n[0] != n[1]) 1 else 0
        }
    }

    private val GRUND = Stellungsentwurf.grundstellung()

    private class Kante(val von: Int, val nach: Int, val zieht: Side)

    fun sortiere(stellungen: List<Stellung>, abbruch: () -> Boolean): List<Stellung> {
        val n = stellungen.size
        if (n < 2) return stellungen
        val m = stellungen.map { Merkmal(it.platzierung) }
        val index = stellungen.withIndex().groupBy({ it.value.platzierung }, { it.index })

        val kanten = mutableListOf<Kante>()
        for (i in 0 until n) {
            if (abbruch()) return stellungen
            for (fen in moeglicheZustaende(stellungen[i])) {
                val b = neuesBrett(fen)
                val zieht = b.sideToMove
                for (z in MoveGenerator.generatePseudoLegalMoves(b)) {
                    if (!b.doMove(z)) continue
                    val nach = b.fen.substringBefore(' ')
                    for (j in index[nach].orEmpty()) {
                        val passt = stellungen[j].amZug.let { it == null || it == zieht.flip() }
                        if (passt && j != i && m[i].kannFolgen(m[j])) kanten += Kante(i, j, zieht)
                    }
                    b.undoMove()
                }
            }
        }

        // Kanten mit kleinem, nicht negativem Fortschritt zuerst
        kanten.sortWith(compareBy<Kante> { if (m[it.nach].fortschritt >= m[it.von].fortschritt) 0 else 1 }
            .thenBy { if (m[it.von].start) 0 else 1 }
            .thenBy { m[it.von].fortschritt }
            .thenBy { m[it.nach].fortschritt - m[it.von].fortschritt })
        val nachfolger = arrayOfNulls<Kante>(n)
        val vorgaenger = arrayOfNulls<Kante>(n)
        for (k in kanten) {
            if (nachfolger[k.von] != null || vorgaenger[k.nach] != null) continue
            // Zugrecht muss entlang der Kette wechseln
            if (vorgaenger[k.von]?.zieht == k.zieht || nachfolger[k.nach]?.zieht == k.zieht) continue
            var x = k.nach
            while (x != k.von) x = nachfolger[x]?.nach ?: break
            if (x == k.von) continue // Kreis
            nachfolger[k.von] = k
            vorgaenger[k.nach] = k
        }

        val ketten = (0 until n).filter { vorgaenger[it] == null }
            .map { kopf -> generateSequence(kopf) { nachfolger[it]?.nach }.toList() }
            .toMutableList()
        ketten.sortWith(compareBy({ if (m[it.first()].start) 0 else 1 }, { m[it.first()].fortschritt }))

        val folge = ketten.removeAt(0).toMutableList()
        while (ketten.isNotEmpty()) {
            val ende = m[folge.last()]
            val naechste = ketten.minByOrNull { k ->
                val kopf = m[k.first()]
                (if (ende.kannFolgen(kopf)) 0 else 1_000_000) + ende.abstand(kopf) * 30 +
                    (kopf.fortschritt - ende.fortschritt).let { if (it < 0) -it * 3 else it }
            }!!
            ketten.remove(naechste)
            folge += naechste
        }
        val kosten = Kosten(n, kanten, { m[it].start }, { m[it].fortschritt }) { a, b ->
            if (m[a].kannFolgen(m[b])) 1_000 + m[a].abstand(m[b]) * 100 else 1_000_000
        }
        return verbessere(folge.toIntArray(), kosten, abbruch).map { stellungen[it] }
    }

    /** Bewertet eine ganze Reihenfolge; das Zugrecht wird als Zustand (Weiß/Schwarz am Zug) mitgeführt. */
    private class Kosten(
        n: Int, kanten: List<Kante>, private val start: (Int) -> Boolean, private val fortschritt: (Int) -> Int,
        lueckenkosten: (Int, Int) -> Int
    ) {
        private val zieht = Array(n) { IntArray(n) } // Bit 1 = Weiß, Bit 2 = Schwarz
        private val luecke = Array(n) { a -> IntArray(n) { b -> if (a == b) 0 else lueckenkosten(a, b) } }

        init {
            for (k in kanten) zieht[k.von][k.nach] = zieht[k.von][k.nach] or (k.zieht.ordinal + 1)
        }

        fun istBruch(a: Int, b: Int) = zieht[a][b] == 0

        fun von(folge: IntArray): Long {
            val erste = folge[0]
            var w = fortschritt(erste).toLong()
            var s = w
            for (i in 1 until folge.size) {
                val a = folge[i - 1]
                val b = folge[i]
                val sprung = minOf(w, s) + luecke[a][b]
                // Rückschritt (z. B. Figur zurück aufs Ausgangsfeld) ist möglich, aber unwahrscheinlicher
                val rueck = maxOf(0, fortschritt(a) - fortschritt(b))
                val neuS = if (zieht[a][b] and 1 != 0) minOf(sprung, w + rueck) else sprung
                val neuW = if (zieht[a][b] and 2 != 0) minOf(sprung, s + rueck) else sprung
                w = neuW
                s = neuS
            }
            val ohneStart = (1 until folge.size).any { start(folge[it]) }
            return minOf(w, s) + if (ohneStart) 10_000_000L else 0L
        }
    }

    /** Lokale Suche: Blöcke verschieben oder umdrehen, solange es besser wird. */
    private fun verbessere(anfang: IntArray, kosten: Kosten, abbruch: () -> Boolean): IntArray {
        var beste = anfang
        var wert = kosten.von(beste)
        val n = beste.size
        val probe = IntArray(n)
        repeat(30) {
            var besser = false
            for (laenge in 1 until n) {
                for (i in 0..n - laenge) {
                    // lange Blöcke nur an Bruchstellen schneiden, sonst wird es kubisch
                    if (laenge > 8 && !(istSchnitt(beste, i, kosten) && istSchnitt(beste, i + laenge, kosten))) continue
                    if (abbruch()) return beste
                    for (j in 0..n - laenge) for (gedreht in 0..1) {
                        if (j == i && (gedreht == 0 || laenge == 1)) continue
                        var q = 0
                        var r = 0
                        for (p in 0 until n) {
                            probe[p] = if (p >= j && p < j + laenge) {
                                beste[if (gedreht == 0) i + q++ else i + laenge - 1 - q++]
                            } else {
                                if (r == i) r += laenge
                                beste[r++]
                            }
                        }
                        val neu = kosten.von(probe)
                        if (neu < wert) {
                            wert = neu
                            beste = probe.copyOf()
                            besser = true
                        }
                    }
                }
            }
            if (!besser) return beste
        }
        return beste
    }

    private fun istSchnitt(folge: IntArray, i: Int, kosten: Kosten) =
        i == 0 || i == folge.size || kosten.istBruch(folge[i - 1], folge[i])
}
