package de.schachcoach

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.SchachOberflaeche
import de.schachcoach.ui.analyse.AnalyseViewModel
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** F3: nie gespielte Engine-Züge werden nicht Teil der Partie. E17-Rest: deutsche Notation in der Suche. */
@RunWith(RobolectricTestRunner::class)
class KorrekturFAnalyseTest {
    private val engine = FakeEngine()
    private val container = testContainer(engine)

    private fun oeffne(): AnalyseViewModel {
        val id = block { container.partien.neueStellung(GRUNDSTELLUNG_FEN) }
        val vm = AnalyseViewModel(container, SavedStateHandle(mapOf("id" to id)))
        vm.setzeSichtbar(true)
        warte("geladen") { vm.zustand.value.stand != null }
        return vm
    }

    private val AnalyseViewModel.haupt get() = zustand.value.stand!!.hauptvariante().drop(1).map { it.san }

    private fun AnalyseViewModel.zieh(von: Square, nach: Square) {
        tippe(von)
        tippe(nach)
        warte("Engine fertig") { zustand.value.sucht == null }
    }

    /** Nach 1. e4 e5 eine Fortsetzung ohne Matt anzeigen und anhalten. */
    private fun fortsetzungGezeigt(): AnalyseViewModel {
        val vm = oeffne()
        vm.zieh(Square.E2, Square.E4)
        vm.zieh(Square.E7, Square.E5)
        engine.gib(vm.zustand.value.stand!!.aktuell.fen, Wertung.Cp(30) to "f1c4 g8f6 d2d3 f8c5")
        vm.zeigeMatt()
        warte("Ergebnis") { vm.zustand.value.matt?.ergebnis != null }
        vm.mattPause()
        return vm
    }

    @Test
    fun eigeneZuegeBleibenDieHauptvariante() {
        val vm = fortsetzungGezeigt()
        vm.zieh(Square.G1, Square.F3)
        vm.zieh(Square.B8, Square.C6)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6"), vm.haupt)
        // Die gezeigte Folge bleibt als Nebenvariante.
        assertTrue(vm.zustand.value.stand!!.knoten.values.any { it.san == "Bc4" })
    }

    @Test
    fun abHierUebernimmtNurDasGezeigte() {
        val vm = fortsetzungGezeigt()
        vm.mattSchritt(1)
        vm.abHier()
        warte("fertig") { vm.zustand.value.sucht == null }
        assertEquals(listOf("e4", "e5", "Bc4"), vm.haupt)
        assertEquals(4, vm.zustand.value.stand!!.knoten.size)
    }

    @Test
    fun hinweisAusDerAnsichtFuegtNichtsEin() {
        val vm = fortsetzungGezeigt()
        vm.hinweis()
        warte("Hinweis") { vm.zustand.value.hinweis != null && vm.zustand.value.sucht == null }
        assertEquals(3, vm.zustand.value.stand!!.knoten.size)
    }

    @Test
    fun sucheFindetAuchDeutscheNotation() {
        block { container.partien.fuegeGespeicherteEin("A", "1. e4 e5 2. Nf3 *") }
        fun suche(s: String) = block { container.partien.gespeicherte(s).first() }.map { it.titel }
        assertEquals(listOf("A"), suche("Sf3"))
        assertEquals(listOf("A"), suche("Nf3"))
        assertEquals(listOf("A"), suche("e5 2. Sf3"))
    }
}

/** F4/E14: nie zwei Analysen, kein Ziel doppelt. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class KorrekturFNavigationTest {
    @get:Rule
    val regel = createComposeRule()
    private val container = testContainer()

    @Test
    fun jedesZielNurEinmal() {
        lateinit var nav: NavHostController
        regel.setContent {
            nav = rememberNavController()
            SchachOberflaeche(container, nav)
        }
        val id = block { container.partien.fuegeGespeicherteEin("x", "1. e4 *") }
        regel.waitForIdle()
        val n = Navigator(nav, container)
        fun anzahl(route: String) = nav.currentBackStack.value.count { it.destination.route == route }
        fun tue(f: Navigator.() -> Unit) {
            regel.runOnUiThread { n.f() }
            regel.waitForIdle()
        }
        for ((route, weg) in listOf<Pair<String, Navigator.() -> Unit>>(
            "einstellungen" to { einstellungen() },
            "lizenzen" to { lizenzen() },
            "gespeichert" to { gespeichert() },
            "editor?fen={fen}" to { editor() },
            "analyse/{id}" to { partie(id) },
            "auswertung/{id}" to { auswertung(id) },
        )) {
            tue {
                weg()
                weg()
            }
            assertEquals(1, anzahl(route), route)
        }
        // Aus der Auswertung zur Stellung: die alte Analyse wird ersetzt.
        tue { partie(id) }
        assertEquals(1, anzahl("analyse/{id}"))
    }
}

/** F17: das Datum im Titel folgt der App-Sprache, nicht der des Geräts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class KorrekturFDatumTest {
    init {
        ApplicationProvider.getApplicationContext<SchachApp>().container.erkennung =
            FakeErkennung().also { it.gib(*stellungen("e2e4").toTypedArray()) }
    }

    @get:Rule
    val regel = createAndroidComposeRule<MainActivity>()

    @Test
    fun titelAusMehrerenBildernMitDeutschemDatum() {
        val c = ApplicationProvider.getApplicationContext<SchachApp>().container
        regel.waitForIdle()
        val bilder = listOf(testBild(), testBild())
        regel.runOnUiThread { c.eingang.value = bilder }
        regel.waitUntil(15_000) { regel.onAllNodesWithTag("uebersicht").fetchSemanticsNodes().isNotEmpty() }
        regel.onNodeWithTag("uebersicht").performScrollToNode(hasTestTag("speichern"))
        regel.onNodeWithTag("speichern").performScrollTo().performClick()
        regel.waitUntil(15_000) { block { c.partien.gespeicherte().first() }.isNotEmpty() || regel.onAllNodesWithTag("name_feld").fetchSemanticsNodes().isNotEmpty() }
        val titel = block { c.partien.gespeicherte().first() }.map { it.titel }
        val monatDeutsch = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, java.util.Locale.GERMANY).format(java.util.Date())
        assertTrue(titel.single().endsWith(monatDeutsch), titel.toString())
    }
}
