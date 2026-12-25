package de.schachcoach

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.MattErgebnis
import de.schachcoach.core.engine.Variante
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.daten.Darstellung
import de.schachcoach.ui.SchachOberflaeche
import de.schachcoach.ui.analyse.AnalyseViewModel
import de.schachcoach.ui.analyse.MattAnzeige
import de.schachcoach.ui.analyse.MattBereich
import de.schachcoach.ui.analyse.StaerkeWahl
import de.schachcoach.ui.analyse.Suchart
import de.schachcoach.ui.analyse.pfeile
import de.schachcoach.ui.brett.Schachbrett
import de.schachcoach.ui.gespeichert.pgnText
import de.schachcoach.ui.theme.SchachTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MATT2 = "7k/8/5K2/8/8/8/8/6Q1 w - - 0 1"

/** Arbeitet eine kurze Zeit lang alles ab, auch wenn nichts erwartet wird. */
private fun ruhe(ms: Long = 300) {
    val ende = System.currentTimeMillis() + ms
    while (System.currentTimeMillis() < ende) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
}

/** Korrekturen E1 bis E17 an ViewModel und Ablage. */
@RunWith(RobolectricTestRunner::class)
class KorrekturETest {
    private val engine = FakeEngine()
    private val container = testContainer(engine)

    private fun oeffne(fen: String = GRUNDSTELLUNG_FEN, seite: String? = null): Pair<AnalyseViewModel, Long> {
        val id = block { container.partien.neueStellung(fen, seite) }
        return oeffneId(id) to id
    }

    private fun oeffneId(id: Long): AnalyseViewModel {
        val vm = AnalyseViewModel(container, SavedStateHandle(mapOf("id" to id)))
        vm.setzeSichtbar(true)
        warte("geladen") { vm.zustand.value.stand != null }
        return vm
    }

    private val AnalyseViewModel.z get() = zustand.value
    private val AnalyseViewModel.sans get() = z.stand!!.hauptvariante().drop(1).map { it.san }
    private val AnalyseViewModel.alleSans get() = z.stand!!.knoten.values.map { it.san }
    private val AnalyseViewModel.feedbackSans get() = z.feedback.keys.mapNotNull { z.stand!!.knoten[it]?.san }.toSet()
    private fun AnalyseViewModel.zug(von: Square, nach: Square) {
        tippe(von)
        tippe(nach)
    }

    private fun mattBisSchritt2(seite: String?): AnalyseViewModel {
        engine.gib(MATT2, Wertung.Matt(2) to "f6f7 h8h7 g1g7")
        val (vm) = oeffne(MATT2, seite)
        ruhe()
        vm.zeigeMatt()
        warte("Matt") { vm.z.matt?.ergebnis != null }
        vm.mattPause()
        vm.mattSchritt(1)
        vm.mattSchritt(1)
        return vm
    }

    @Test
    fun e1GezeigteMattlinieBleibtNachEigenemZug() {
        val vm = mattBisSchritt2(null)
        vm.zug(Square.G1, Square.G2)
        ruhe()
        assertEquals(listOf("Kf7", "Kh7", "Qg7#"), vm.sans)
        assertTrue("Qg2" in vm.alleSans)
        assertTrue(!vm.z.stand!!.istHauptvariante(vm.z.stand!!.aktuellId))
    }

    @Test
    fun e1GegenDieEngineKommenNurGezeigteZuegeInDiePartie() {
        val vm = mattBisSchritt2("BLACK")
        vm.abHier()
        ruhe()
        assertEquals(listOf("Kf7", "Kh7"), vm.sans)
    }

    @Test
    fun e2GegnerWahlWaehrendDerMattsucheBrichtSieNichtAb() {
        val (vm) = oeffne()
        ruhe()
        val halt = CompletableDeferred<Unit>()
        engine.haltAnalyse = halt
        vm.zeigeMatt()
        ruhe()
        vm.setzeEngineSeite(Side.BLACK)
        ruhe()
        assertEquals(Suchart.MATT, vm.z.sucht)
        engine.haltAnalyse = null
        halt.complete(Unit)
        warte("Matt-Ergebnis") { vm.z.matt?.ergebnis != null }
    }

    @Test
    fun e3ErneutVersuchenStartetDieMattsucheWieder() {
        val (vm) = oeffne()
        ruhe()
        engine.wirft = true
        vm.zeigeMatt()
        warte("Fehler") { vm.z.engineFehler }
        engine.wirft = false
        vm.erneutVersuchen()
        warte("Matt-Ergebnis") { vm.z.matt?.ergebnis != null }
    }

    @Test
    fun e4ImportNimmtKeineLeerenPartien() {
        val muell = listOf(
            "Hallo Anna, wir sehen uns morgen um 10 Uhr.",
            "***",
            "Einkauf:\n* Milch\n* Brot\n* Eier\n",
            String(ByteArray(100_000).also { java.util.Random(1).nextBytes(it) }, Charsets.UTF_8),
            "1. e4 e5 *\u0000",
        )
        for (text in muell) {
            val (gut, fehlerhaft) = block { container.partien.importiere(text) { n, _ -> "Import $n" } }
            assertEquals(0, gut, text.take(20))
            assertTrue(fehlerhaft >= 1, text.take(20))
        }
        assertEquals(0, block { container.partien.gespeicherte().first() }.size)
        val stellung = "[SetUp \"1\"]\n[FEN \"4k3/8/8/8/8/8/8/4K2R w - - 0 1\"]\n\n*\n"
        assertEquals(1 to 0, block { container.partien.importiere(stellung) { n, _ -> "Import $n" } })
    }

    @Test
    fun e5SpeichernNachDemAufraeumenLegtDenDatensatzWiederAn() {
        val (vm, id) = oeffne()
        vm.zug(Square.E2, Square.E4)
        ruhe()
        repeat(5) {
            Thread.sleep(3)
            block { container.partien.neueStellung(GRUNDSTELLUNG_FEN) }
        }
        assertNull(block { container.partien.lade(id) })
        vm.speichere("Meine Partie")
        warte("gespeichert") { vm.z.gespeichert }
        val p = assertNotNull(block { container.partien.lade(id) })
        assertEquals("Meine Partie", p.titel)
        assertTrue("e4" in p.pgn)
    }

    @Test
    fun e6ZuruecknehmenBeimZurueckblaetternLoeschtNichts() {
        val id = block { container.partien.fuegeGespeicherteEin("Lang", "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 *") }
        val vm = oeffneId(id)
        vm.setzeEngineSeite(Side.BLACK)
        vm.vor()
        vm.vor()
        ruhe()
        vm.nimmZurueck()
        ruhe()
        assertEquals(6, vm.sans.size)
    }

    @Test
    fun e12OhneEigenenZugGibtEsNichtsZurueckzunehmen() {
        engine.antworte(GRUNDSTELLUNG_FEN, "d2d4")
        val (vm) = oeffne(seite = "WHITE")
        warte("Engine-Zug") { vm.sans == listOf("d4") }
        ruhe()
        vm.nimmZurueck()
        ruhe()
        assertEquals(listOf("d4"), vm.sans)
    }

    @Test
    fun e7AlternativpfeilNurAmBewertetenZug() {
        engine.gib(GRUNDSTELLUNG_FEN, Wertung.Cp(40) to "e2e4", Wertung.Cp(30) to "d2d4")
        engine.gib("rnbqkbnr/pppppppp/8/8/6P1/8/PPPPPP1P/RNBQKBNR b", Wertung.Cp(250) to "e7e5")
        val (vm) = oeffne(seite = "BLACK")
        ruhe()
        vm.zug(Square.G2, Square.G4)
        warte("Antwort") { vm.sans.size == 2 && vm.z.sucht == null }
        assertEquals(emptyList(), pfeile(vm.z))
    }

    @Test
    fun e8HinweisWaehrendDerStellungsanalyseSetztSieFort() {
        val halt = CompletableDeferred<Unit>()
        engine.haltAnalyse = halt
        val (vm) = oeffne()
        ruhe()
        vm.hinweis()
        ruhe()
        engine.haltAnalyse = null
        halt.complete(Unit)
        warte("Hinweis") { vm.z.hinweis != null && vm.z.sucht == null }
        ruhe()
        assertNotNull(vm.z.bewertung)
    }

    @Test
    fun e8KeinHinweisSolangeDieEngineZieht() {
        val halt = CompletableDeferred<Unit>()
        engine.haltZug = halt
        val (vm) = oeffne(seite = "BLACK")
        ruhe()
        vm.zug(Square.E2, Square.E4)
        warte("Engine zieht") { vm.z.sucht == Suchart.ENGINEZUG }
        vm.hinweis()
        ruhe()
        engine.haltZug = null
        halt.complete(Unit)
        warte("Antwort") { vm.sans.size == 2 }
        assertNull(vm.z.hinweis)
    }

    @Test
    fun e10NutzerZiehtNichtFuerDieEngine() {
        val (vm) = oeffne(seite = "BLACK")
        ruhe()
        val halt = CompletableDeferred<Unit>()
        engine.haltAnalyse = halt
        vm.zug(Square.E2, Square.E4)
        warte("Bewertung") { vm.z.sucht == Suchart.BEWERTUNG }
        vm.zug(Square.E7, Square.E5)
        vm.ziehe(Square.D7, Square.D5)
        assertEquals(listOf("e4"), vm.sans)
        engine.haltAnalyse = null
        halt.complete(Unit)
        warte("Antwort") { vm.sans.size == 2 && vm.z.sucht == null }
        assertEquals(setOf("e4"), vm.feedbackSans)
    }

    @Test
    fun e11SchnelleZuegeBekommenAlleFeedback() {
        val (vm) = oeffne()
        ruhe()
        val halt = CompletableDeferred<Unit>()
        engine.haltAnalyse = halt
        vm.zug(Square.E2, Square.E4)
        ruhe(100)
        vm.zug(Square.E7, Square.E5)
        ruhe(100)
        vm.zug(Square.G1, Square.F3)
        ruhe(100)
        engine.haltAnalyse = null
        halt.complete(Unit)
        warte("fertig") { vm.z.sucht == null }
        ruhe()
        assertEquals(setOf("e4", "e5", "Nf3"), vm.feedbackSans)
    }

    @Test
    fun e11MattZeigenVerwirftDieBewertungNicht() {
        val (vm) = oeffne()
        ruhe()
        val halt = CompletableDeferred<Unit>()
        engine.haltAnalyse = halt
        vm.zug(Square.E2, Square.E4)
        ruhe(100)
        vm.zeigeMatt()
        engine.haltAnalyse = null
        halt.complete(Unit)
        warte("Matt-Ergebnis") { vm.z.matt?.ergebnis != null }
        vm.mattStopp()
        warte("fertig") { vm.z.sucht == null }
        ruhe()
        assertEquals(setOf("e4"), vm.feedbackSans)
    }

    @Test
    fun e18PgnInLatin1UndUtf8() {
        val text = "[White \"Müller – Weiß\"]"
        assertEquals(text, pgnText(text.toByteArray()))
        assertEquals("Müller", pgnText("Müller".toByteArray(Charsets.ISO_8859_1)))
    }

    @Test
    fun e16ZuletztBearbeitetKenntAuchGespeichertePartien() {
        block { container.partien.neueStellung(GRUNDSTELLUNG_FEN) }
        Thread.sleep(5)
        val neu = block { container.partien.fuegeGespeicherteEin("Neu", "1. e4 *") }
        assertEquals(neu, block { container.partien.letzterEntwurf() }?.id)
    }

    @Test
    fun e17SucheTrimmtUndUebergehtTagNamen() {
        block {
            container.partien.fuegeGespeicherteEin("Übung Läufer", "1. e4 *")
            container.partien.fuegeGespeicherteEin("Zwei", "[White \"Magnus\"]\n[Black \"?\"]\n\n1. d4 d5 *")
        }
        fun suche(s: String) = block { container.partien.gespeicherte(s).first() }.map { it.titel }
        assertEquals(listOf("Zwei"), suche("Magnus "))
        assertEquals(emptyList(), suche("White"))
        assertEquals(listOf("Zwei"), suche("d4 d5"))
        assertEquals(listOf("Übung Läufer"), suche(" LÄUFER"))
        assertEquals(2, suche("  ").size)
    }
}

/** Korrekturen an der Oberfläche. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class KorrekturEOberflaecheTest {
    @get:Rule
    val regel = createComposeRule()
    private val engine = FakeEngine()
    private val container = testContainer(engine)

    private fun bis(tag: String) = regel.waitUntil(15_000) { regel.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun e13EditorBehaeltDieZugzaehler() {
        regel.setContent { SchachOberflaeche(container) }
        bis("start_einrichten")
        regel.onNodeWithTag("start_einrichten").performClick()
        bis("analysieren")
        regel.onNodeWithText("FEN einfügen").performScrollTo().performClick()
        regel.onNodeWithTag("fen_feld").performTextInput("4k3/8/8/8/8/8/8/4K2R b - - 98 73")
        regel.onNodeWithTag("fen_ok").performClick()
        regel.onNodeWithTag("analysieren").performScrollTo().performClick()
        bis("matt_zeigen")
        assertTrue("b - - 98 73" in block { container.partien.letzterEntwurf() }!!.pgn)
    }

    @Test
    fun e14DoppeltippOeffnetNurEineAnalyse() {
        lateinit var nav: NavHostController
        regel.setContent {
            nav = rememberNavController()
            SchachOberflaeche(container, nav)
        }
        bis("start_einrichten")
        regel.onNodeWithTag("start_einrichten").performClick()
        bis("analysieren")
        regel.onNodeWithTag("analysieren").performScrollTo()
        regel.mainClock.autoAdvance = false
        regel.onNodeWithTag("analysieren").performClick()
        regel.onNodeWithTag("analysieren").performClick()
        regel.mainClock.autoAdvance = true
        bis("matt_zeigen")
        regel.waitForIdle()
        Thread.sleep(300)
        regel.waitForIdle()
        assertEquals(1, nav.currentBackStack.value.count { it.destination.route == "analyse/{id}" })
    }

    @Test
    fun e21BrettBleibtBeiRtlUngespiegelt() {
        regel.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { SchachTheme { Schachbrett(GRUNDSTELLUNG_FEN) } }
        }
        val a1 = regel.onNodeWithTag("feld_a1").fetchSemanticsNode().boundsInRoot
        val h1 = regel.onNodeWithTag("feld_h1").fetchSemanticsNode().boundsInRoot
        assertTrue(a1.left < h1.left)
    }

    @Test
    fun e21StaerkeknoepfeHabenBeschreibungen() {
        regel.setContent { SchachTheme { StaerkeWahl(5) {} } }
        regel.onNode(hasContentDescription("Stärke verringern")).assertExists()
        regel.onNode(hasContentDescription("Stärke erhöhen")).assertExists()
    }

    private fun mattBereich(varianten: List<Variante>) {
        val id = block { container.partien.neueStellung(GRUNDSTELLUNG_FEN) }
        val vm = AnalyseViewModel(container, SavedStateHandle(mapOf("id" to id)))
        val ergebnis = MattErgebnis.KeinMatt(varianten, abgebrochen = true)
        val folgen = varianten.map { de.schachcoach.ui.analyse.Folge(emptyList(), listOf("e4"), listOf(GRUNDSTELLUNG_FEN), it.wertung, null, true) }
        regel.setContent { SchachTheme { MattBereich(MattAnzeige(0, GRUNDSTELLUNG_FEN, ergebnis, folgen), vm) } }
        regel.onNodeWithText("Suche abgebrochen").assertExists()
        regel.onNode(hasText("Kein erzwungenes Matt", substring = true)).assertDoesNotExist()
    }

    @Test
    fun e23AbgebrochenMitTeilvarianten() = mattBereich(listOf(Variante(1, Wertung.Cp(30), 5, listOf("e2e4"))))

    @Test
    fun e23AbgebrochenOhneVarianten() = mattBereich(emptyList())

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun e22EnglischeOberflaecheMitEnglischenZahlen() {
        val id = block { container.partien.neueStellung(GRUNDSTELLUNG_FEN) }
        lateinit var nav: NavHostController
        regel.setContent {
            nav = rememberNavController()
            SchachOberflaeche(container, nav)
        }
        regel.waitForIdle()
        regel.runOnUiThread { nav.navigate("analyse/$id") }
        regel.waitUntil(15_000) { regel.onAllNodes(hasText("+0.30", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }
}

/** Korrekturen an der Activity. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-rDE-w411dp-h891dp-notnight-xxhdpi")
class KorrekturEActivityTest {
    private val app get() = ApplicationProvider.getApplicationContext<SchachApp>()

    @Test
    fun e9StatussymboleFolgenDemThemaDerApp() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            fun hell(): Boolean {
                var x = false
                s.onActivity { x = WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars }
                return x
            }
            for ((darstellung, dunkleSymbole) in listOf(Darstellung.DUNKEL to false, Darstellung.HELL to true)) {
                app.container.einstellungen.aendere { it.copy(darstellung = darstellung) }
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
                ruhe()
                assertEquals(dunkleSymbole, hell(), darstellung.name)
            }
        }
    }

    @Test
    fun e15AlterTeilenIntentAusDemVerlaufWirdUebergangen() {
        val i = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, Uri.parse("content://fremd/1"))
            .addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY or Intent.FLAG_ACTIVITY_NEW_TASK)
        app.container.eingang.value = emptyList()
        val c = Robolectric.buildActivity(MainActivity::class.java, i).create()
        assertEquals(emptyList(), app.container.eingang.value)
        c.close()
    }
}
