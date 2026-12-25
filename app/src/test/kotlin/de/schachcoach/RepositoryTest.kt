package de.schachcoach

import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.auswertung.PartieKennzahlen
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class RepositoryTest {
    private val partien = testContainer().partien

    @Test
    fun entwurfErscheintErstNachDemSpeichernInDerListe(): Unit = block {
        val id = partien.neueStellung(GRUNDSTELLUNG_FEN)
        assertTrue(partien.gespeicherte().first().isEmpty())
        assertEquals(id, partien.letzterEntwurf()?.id)
        partien.speichere(id, "Meine Eröffnung")
        assertEquals(listOf("Meine Eröffnung"), partien.gespeicherte().first().map { it.titel })
        // Zuletzt bearbeitet ist auch eine gespeicherte Partie.
        assertEquals(id, partien.letzterEntwurf()?.id)
    }

    @Test
    fun alteEntwuerfeWerdenAufgeraeumtGespeicherteNicht(): Unit = block {
        val erste = partien.neueStellung(GRUNDSTELLUNG_FEN)
        partien.speichere(erste, "bleibt")
        val entwuerfe = List(8) { partien.neueStellung(GRUNDSTELLUNG_FEN) }
        assertNotNull(partien.lade(erste))
        assertNull(partien.lade(entwuerfe[0]))
        assertNotNull(partien.lade(entwuerfe.last()))
    }

    @Test
    fun suchenUmbenennenLoeschenUndWiederherstellen(): Unit = block {
        val a = partien.fuegeGespeicherteEin("Sizilianisch 100%", "1. e4 c5 *")
        partien.fuegeGespeicherteEin("Französisch", "1. e4 e6 *")
        assertEquals(1, partien.gespeicherte("sizil").first().size)
        assertEquals(1, partien.gespeicherte("100%").first().size)
        assertEquals(0, partien.gespeicherte("1_0").first().size)
        partien.benenne(a, "Neu")
        val weg = partien.loesche(a)!!
        assertEquals("Neu", weg.titel)
        assertEquals(1, partien.gespeicherte().first().size)
        partien.stelleWiederHer(weg)
        assertEquals(weg, partien.lade(a))
    }

    @Test
    fun importZaehltLesbareUndFehlerhaftePartien(): Unit = block {
        val text = "[White \"A\"]\n[Black \"B\"]\n\n1. e4 e5 *\n\n[White \"C\"]\n\n1. e4 Qh4 *\n"
        val (gut, fehlerhaft) = partien.importiere(text) { n, tags -> tags["White"] ?: "$n" }
        assertEquals(2, gut)
        assertEquals(1, fehlerhaft)
        assertEquals(setOf("A", "C"), partien.gespeicherte().first().map { it.titel }.toSet())
    }

    @Test
    fun kennzahlenFuerDenFortschritt(): Unit = block {
        val a = partien.fuegeGespeicherteEin("a", "1. e4 *")
        val b = partien.fuegeGespeicherteEin("b", "1. d4 *")
        partien.setzeAuswertung(a, Nutzerfarbe.WEISS, PartieKennzahlen(81.5, 20, 1, 2, 3))
        assertEquals(listOf(PartieKennzahlen(81.5, 20, 1, 2, 3)), partien.fruehereKennzahlen(ausser = b))
        assertTrue(partien.fruehereKennzahlen(ausser = a).isEmpty())
        assertEquals("WEISS", partien.lade(a)?.nutzerfarbe)
    }
}
