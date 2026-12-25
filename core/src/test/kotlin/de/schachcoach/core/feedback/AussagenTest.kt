package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.intern.brett
import de.schachcoach.core.engine.intern.zugVonUci
import org.junit.Assert.*
import org.junit.Test

private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/** Jede stellungsbezogene Aussage: eine Beispielstellung positiv und eine negativ. */
class AussagenTest {

    private fun gut(fen: String, u: String, praefix: String = "gut", voriger: Pair<Square, PieceType>? = null): List<Aussage> {
        val b = brett(fen)
        return ZugMerkmale.vorzuege(b, b.zugVonUci(u)!!, praefix, voriger)
    }

    private fun schlecht(fen: String, u: String, vararg antwort: String): List<Aussage> {
        val b = brett(fen)
        return ZugMerkmale.schwaechen(b, b.zugVonUci(u)!!, antwort.toList())
    }

    private fun da(k: String, l: List<Aussage>): String {
        val a = l.firstOrNull { it.schluessel == k }
        assertNotNull("$k fehlt in ${l.map { it.schluessel }}", a)
        return DeutscheTexte.text(a!!)
    }

    private fun fehlt(k: String, l: List<Aussage>) = assertFalse("$k unerwartet", l.any { it.schluessel == k })

    @Test fun gabel() {
        val fen = "r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1"
        assertEquals("Gabel: Dein Springer auf c7 greift gleichzeitig den Turm auf a8 und den König auf e8 an.",
            da("gut.gabel", gut(fen, "d5c7")))
        fehlt("gut.gabel", gut(fen, "d5b4"))
        // Die Dame schlägt die Gabelfigur: keine Gabel.
        fehlt("gut.gabel", gut("r2qk3/8/8/3N4/8/8/8/4K3 w - - 0 1", "d5c7"))
    }

    @Test fun fesselung() {
        val fen = "4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1"
        assertEquals("Fesselung: Dein Läufer auf b5 fesselt den Springer auf c6, denn dahinter steht der König auf e8.",
            da("gut.fesselung", gut(fen, "f1b5")))
        fehlt("gut.fesselung", gut(fen, "f1c4"))
    }

    @Test fun schlag() {
        assertEquals("Du schlägst den Turm auf d5 und bekommst auf diesem Feld mehr, als du hergibst.",
            da("gut.schlag", gut("4k3/8/8/3r4/8/8/8/3QK3 w - - 0 1", "d1d5")))
        fehlt("gut.schlag", gut("4k3/8/4p3/3p4/8/8/8/3QK3 w - - 0 1", "d1d5"))
    }

    @Test fun zurueckschlagen() {
        val fen = "4k3/8/8/8/3n4/8/8/3QK3 w - - 0 1"
        val mit = gut(fen, "d1d4", voriger = Square.D4 to PieceType.KNIGHT)
        assertEquals("Du schlägst den Springer auf d4 zurück.", da("gut.zurueckschlagen", mit))
        fehlt("gut.schlag", mit)
        fehlt("gut.zurueckschlagen", gut(fen, "d1d4"))
    }

    @Test fun rettet() {
        val fen = "3rk3/8/8/8/8/8/8/3QK3 w - - 0 1"
        assertEquals("Du bringst deine Dame auf g4 in Sicherheit.", da("gut.rettet", gut(fen, "d1g4")))
        fehlt("gut.rettet", gut(fen, "d1d2"))
    }

    @Test fun rochade() {
        val fen = "4k3/8/8/8/8/8/8/4K2R w K - 0 1"
        da("gut.rochade", gut(fen, "e1g1"))
        fehlt("gut.rochade", gut(fen, "e1f1"))
    }

    @Test fun entwicklungUndZentrum() {
        assertEquals("Du entwickelst deinen Springer auf f3.", da("gut.entwicklung", gut(START, "g1f3")))
        fehlt("gut.entwicklung", gut(START, "e2e4"))
        assertEquals("Du besetzt mit einem Bauern das Zentrumsfeld e4.", da("gut.zentrum", gut(START, "e2e4")))
        fehlt("gut.zentrum", gut(START, "e2e3"))
    }

    @Test fun umwandlung() {
        assertEquals("Dein Bauer wird zu einer Dame.", da("gut.umwandlung", gut("8/P6k/8/8/8/8/8/4K3 w - - 0 1", "a7a8q")))
        fehlt("gut.umwandlung", gut("1r6/P6k/8/8/8/8/8/4K3 w - - 0 1", "a7a8q"))
    }

    @Test fun ideenForm() {
        val l = gut(START, "g1f3", "idee")
        assertEquals("Der Zug entwickelt deinen Springer auf f3.", da("idee.entwicklung", l))
        assertTrue(l.all { it.schluessel.startsWith("idee.") && it.schluessel in DeutscheTexte.vorlagen })
        da("idee.matt_gegeben", gut("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "d1d8", "idee"))
    }

    /** Jede Ideen-Aussage mit derselben Positiv- und Negativstellung wie ihr Gegenstück. */
    @Test fun alleIdeenPositivUndNegativ() {
        class Fall(val k: String, val fen: String, val ja: String, val nein: String, val voriger: Pair<Square, PieceType>? = null)
        val faelle = listOf(
            Fall("idee.matt_gegeben", "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "d1d8", "d1d2"),
            Fall("idee.gabel", "r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1", "d5c7", "d5b4"),
            Fall("idee.fesselung", "4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1", "f1b5", "f1c4"),
            Fall("idee.schlag", "4k3/8/8/3r4/8/8/8/3QK3 w - - 0 1", "d1d5", "d1d4"),
            Fall("idee.zurueckschlagen", "4k3/8/8/8/3n4/8/8/3QK3 w - - 0 1", "d1d4", "d1d3", Square.D4 to PieceType.KNIGHT),
            Fall("idee.zurueckschlagen_ausgleich", "1n2k3/8/8/8/3n4/2B5/8/4K3 w - - 0 1", "c3d4", "c3b4", Square.D4 to PieceType.BISHOP),
            Fall("idee.rettet", "3rk3/8/8/8/8/8/8/3QK3 w - - 0 1", "d1g4", "d1d2"),
            Fall("idee.rochade", "4k3/8/8/8/8/8/8/4K2R w K - 0 1", "e1g1", "e1f1"),
            Fall("idee.entwicklung", START, "g1f3", "e2e4"),
            Fall("idee.zentrum", START, "e2e4", "e2e3"),
            Fall("idee.umwandlung", "8/P6k/8/8/8/8/8/4K3 w - - 0 1", "a7a8q", "e1d1"),
        )
        for (f in faelle) {
            val text = da(f.k, gut(f.fen, f.ja, "idee", f.voriger))
            assertFalse(text, '{' in text)
            fehlt(f.k, gut(f.fen, f.nein, "idee", f.voriger))
        }
        // Alle idee-Schlüssel der Textquelle sind abgedeckt (idee.matt kommt aus der Wertung).
        assertEquals(DeutscheTexte.vorlagen.keys.filter { it.startsWith("idee.") }.toSet(),
            faelle.map { it.k }.toSet() + "idee.matt")
    }

    @Test fun einstufungsTexte() {
        assertEquals(listOf("Bester Zug", "Guter Zug", "Ungenauigkeit", "Fehler", "Patzer"),
            Einstufung.values().map { DeutscheTexte.text(Aussage(it.schluessel)) })
    }

    @Test fun figurZiehtUngedeckt() {
        val fen = "4k3/8/8/4p3/8/5N2/8/4K3 w - - 0 1"
        assertEquals("Dein Springer auf d4 ist dort angegriffen und ungedeckt.", da("figur.zieht_ungedeckt", schlecht(fen, "f3d4")))
        assertTrue(schlecht(fen, "f3h4").none { it.schluessel.startsWith("figur.") })
    }

    @Test fun figurZiehtSchlagbar() {
        val fen = "4k3/8/8/4p3/8/2P2N2/8/4K3 w - - 0 1"
        da("figur.zieht_schlagbar", schlecht(fen, "f3d4"))
        fehlt("figur.zieht_schlagbar", schlecht(fen, "f3h4"))
    }

    @Test fun figurEntbloesst() {
        val fen = "4k3/8/5b2/8/3N4/2P5/8/4K3 w - - 0 1"
        assertEquals("Durch deinen Zug ist dein Springer auf d4 jetzt angegriffen und nicht ausreichend gedeckt.",
            da("figur.entbloesst", schlecht(fen, "c3c4")))
        fehlt("figur.entbloesst", schlecht(fen, "e1d2"))
    }

    @Test fun figurHaengtWeiterhin() {
        val fen = "4k3/8/5b2/8/3N4/8/8/4K3 w - - 0 1"
        da("figur.haengt_weiterhin", schlecht(fen, "e1d1"))
        fehlt("figur.haengt_weiterhin", schlecht(fen, "d4b3"))
    }

    @Test fun figurSchlagbarWennVorherImSchach() {
        da("figur.schlagbar", schlecht("4r1k1/8/5b2/8/3N4/8/8/4K3 w - - 0 1", "e1d1"))
        fehlt("figur.schlagbar", schlecht("4r1k1/8/8/8/3N4/8/8/4K3 w - - 0 1", "e1d1"))
    }

    @Test fun gabelErlaubt() {
        val fen = "4k3/8/8/8/1n6/8/7P/R3K3 w - - 0 1"
        assertEquals("Dein Zug erlaubt die Gabel Sc2+: Dann greift der Springer auf c2 gleichzeitig deinen Turm auf a1 und deinen König auf e1 an.",
            da("gabel.erlaubt", schlecht(fen, "h2h3", "b4c2")))
        fehlt("gabel.erlaubt", schlecht(fen, "h2h3", "b4d5"))
    }

    @Test fun eigeneFesselung() {
        val fen = "4k3/8/8/8/7b/8/5N2/3K4 w - - 0 1"
        assertEquals("Dein Springer auf f2 ist jetzt gefesselt, weil dahinter dein König steht.",
            da("fesselung.eigene", schlecht(fen, "d1e1")))
        fehlt("fesselung.eigene", schlecht(fen, "d1c1"))
    }

    @Test fun materialverlust() {
        val fen = "4k3/8/8/4p3/8/5N2/8/4K3 w - - 0 1"
        assertEquals("In der stärksten Antwortfolge (exd4) verlierst du Material im Wert von 3 Bauerneinheiten.",
            da("material.verlust", schlecht(fen, "f3d4", "e5d4")))
        fehlt("material.verlust", schlecht(fen, "f3d4", "e8e7"))
    }

    @Test fun rochadeRecht() {
        val fen = "3qk3/8/8/8/8/8/8/R3K2R w KQ - 0 1"
        da("koenig.rochade_verloren", schlecht(fen, "e1e2"))
        fehlt("koenig.rochade_verloren", schlecht(fen, "e1g1"))
        da("koenig.rochade_teilweise", schlecht(fen, "h1g1"))
        fehlt("koenig.rochade_teilweise", schlecht(fen, "e1g1"))
    }

    @Test fun bauernschild() {
        val fen = "3qk3/8/8/8/8/8/P4PPP/5RK1 w - - 0 1"
        da("koenig.schild", schlecht(fen, "g2g4"))
        fehlt("koenig.schild", schlecht(fen, "a2a3"))
    }

    @Test fun dameFrueh() {
        val fen = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
        da("entwicklung.dame_frueh", schlecht(fen, "d1h5"))
        fehlt("entwicklung.dame_frueh", schlecht(fen, "g1f3"))
    }
}
