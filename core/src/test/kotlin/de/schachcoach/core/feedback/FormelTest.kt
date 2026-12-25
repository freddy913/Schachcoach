package de.schachcoach.core.feedback

import de.schachcoach.core.engine.Wertung
import org.junit.Assert.*
import org.junit.Test

class FormelTest {
    @Test fun gewinnprozent() {
        assertEquals(50.0, Bewertung.gewinnProzent(0), 1e-9)
        assertEquals(59.10, Bewertung.gewinnProzent(100), 0.01)
        assertEquals(100 - Bewertung.gewinnProzent(100), Bewertung.gewinnProzent(-100), 1e-9)
        assertEquals(100.0, Bewertung.gewinnProzent(Wertung.Matt(7)), 0.0)
        assertEquals(0.0, Bewertung.gewinnProzent(Wertung.Matt(-1)), 0.0)
        assertEquals(0.0, Bewertung.gewinnProzent(Wertung.Matt(0)), 0.0)
    }

    @Test fun verlustNieNegativ() {
        assertEquals(0.0, Bewertung.verlust(40.0, 60.0), 0.0)
        assertEquals(20.0, Bewertung.verlust(60.0, 40.0), 0.0)
    }

    @Test fun alleGrenzen() {
        fun e(v: Double) = Bewertung.einstufung(v, false)
        assertEquals(Einstufung.BESTER, e(0.4999))
        assertEquals(Einstufung.GUT, e(0.5))
        assertEquals(Einstufung.GUT, e(4.9999))
        assertEquals(Einstufung.UNGENAUIGKEIT, e(5.0))
        assertEquals(Einstufung.UNGENAUIGKEIT, e(9.9999))
        assertEquals(Einstufung.FEHLER, e(10.0))
        assertEquals(Einstufung.FEHLER, e(14.9999))
        assertEquals(Einstufung.PATZER, e(15.0))
        assertEquals(Einstufung.BESTER, Bewertung.einstufung(40.0, true))
    }

    @Test fun genauigkeit() {
        assertEquals(100.0, Bewertung.genauigkeit(0.0), 0.001)
        assertEquals(63.58, Bewertung.genauigkeit(10.0), 0.01)
        assertEquals(0.0, Bewertung.genauigkeit(100.0), 0.0)
    }
}
