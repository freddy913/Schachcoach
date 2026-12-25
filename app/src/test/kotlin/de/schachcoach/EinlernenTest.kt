package de.schachcoach

import de.schachcoach.bild.EinlernenViewModel
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EinlernenTest {
    private val einlerner = FakeEinlerner()
    private val container = testContainer().also { it.einlerner = einlerner }
    private val ecken = listOf(20f, 20f, 380f, 20f, 380f, 380f, 20f, 380f)

    private fun vm() = EinlernenViewModel(container)

    private fun EinlernenViewModel.foto(platz: Int) {
        nimm(platz, testBild())
        warte("Foto") { !zustand.value.laedt && zustand.value.fotos[platz] != null && zustand.value.ecken == platz }
        bestaetige(platz, ecken)
        warte("Prüfung") { !zustand.value.laedt }
    }

    @Test
    fun zweiGepruefteFotosLernenEinUndLassenSichZuruecksetzen() {
        val vm = vm()
        assertFalse(vm.zustand.value.eingelernt)
        vm.foto(0)
        assertFalse(vm.zustand.value.bereit)
        vm.foto(1)
        assertTrue(vm.zustand.value.bereit)
        // Der Stand übersteht einen Neustart.
        val neu = vm()
        assertTrue(neu.zustand.value.bereit)
        neu.lerne()
        warte("Lernen") { neu.zustand.value.eingelernt }
        assertEquals(1, einlerner.gelernt)
        neu.zuruecksetzen()
        assertFalse(neu.zustand.value.eingelernt)
        assertEquals(listOf(null, null), neu.zustand.value.fotos)
    }

    @Test
    fun ohneGrundstellungKeinEinlernen() {
        einlerner.grundstellung = false
        val vm = vm()
        vm.foto(0)
        val foto = vm.zustand.value.fotos[0]!!
        assertFalse(foto.geprueft)
        assertNotNull(foto.fehler)
        vm.lerne()
        assertNull(vm.zustand.value.fehler)
        assertEquals(0, einlerner.gelernt)
    }
}
