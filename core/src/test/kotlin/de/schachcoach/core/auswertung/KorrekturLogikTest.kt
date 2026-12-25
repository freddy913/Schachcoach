package de.schachcoach.core.auswertung

import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.feedback.*
import org.junit.Assert.*
import org.junit.Test

private fun zug(nr: Int, vorher: Double, verlust: Double = 0.0, keys: List<String> = emptyList()) = ZugBewertung(
    "", "e2e4", "e4", Side.WHITE, nr, Bewertung.einstufung(verlust, verlust == 0.0), verlust, vorher,
    maxOf(0.0, vorher - verlust), Bewertung.genauigkeit(verlust), Wertung.Cp(0), Wertung.Cp(0), keys.map { Aussage(it) },
    null, null, false,
)

class KorrekturLogikTest {
    private fun werte(z: List<ZugBewertung>) = Auswertungslogik.erstelle(z, Nutzerfarbe.WEISS)

    @Test fun b9_keinLobInEntschiedenerStellung() {
        for (stand in listOf(3.0, 97.0)) {
            val k = werte((1..15).map { zug(it, stand) }).staerken.map { it.schluessel }
            assertEquals("bei $stand %", emptyList<String>(), k.filter {
                it in listOf("staerke.serie", "staerke.beste_zuege", "staerke.eroeffnung", "staerke.einzelner_zug")
            })
        }
        val verloren = werte((1..15).map { zug(it, 3.0) }).staerken.map { it.schluessel }
        assertEquals(listOf("staerke.keine"), verloren)
    }

    @Test fun b9_offeneZaehlenUndGrenzen() {
        val z = (1..10).map { zug(it, 10.0) } + (11..14).map { zug(it, 9.9) }
        val s = werte(z).staerken
        assertEquals("Bei 10 von 10 Zügen in noch offener Stellung hast du den besten Zug gefunden.",
            DeutscheTexte.text(s.first { it.schluessel == "staerke.beste_zuege" }))
        assertEquals("Von Zug 1 bis Zug 10 hast du 10 Züge in Folge ohne Ungenauigkeit gespielt.",
            DeutscheTexte.text(s.first { it.schluessel == "staerke.serie" }))
    }

    @Test fun b10_fesselungIstKeinMaterialverlust() {
        assertNotEquals(Schwerpunktart.MATERIAL, Auswertungslogik.art(zug(20, 50.0, 12.0, listOf("fesselung.eigene"))))
        assertEquals(Schwerpunktart.MATERIAL, Auswertungslogik.art(zug(20, 50.0, 12.0, listOf("material.verlust"))))
    }

    @Test fun b14_b15_texte() {
        assertEquals("In dieser Partie lässt sich keine Stärke sicher belegen.", DeutscheTexte.text(Aussage("staerke.keine")))
        assertEquals("Figuren decken: Bei 1 Zug blieb danach eine Figur unzureichend gedeckt.",
            DeutscheTexte.text(Aussage("schwerpunkt.haengende_figuren", mapOf("n" to Argument.Zahl(1)))))
    }
}
