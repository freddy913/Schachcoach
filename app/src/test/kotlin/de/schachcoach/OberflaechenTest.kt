package de.schachcoach

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.ui.SchachOberflaeche
import kotlinx.coroutines.flow.first
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-rDE-w411dp-h891dp-xxhdpi")
class OberflaechenTest {
    @get:Rule
    val regel = createComposeRule()

    private val engine = FakeEngine()
    private val container = testContainer(engine)

    private fun starte() = regel.setContent { SchachOberflaeche(container) }

    private fun bis(tag: String) = regel.waitUntil(15_000) { regel.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun tippe(tag: String) {
        bis(tag)
        regel.onNodeWithTag(tag).performClick()
    }

    @Test
    fun spielenZugPerAntippenUndPerZiehen() {
        engine.antworte("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b", "e7e5")
        starte()
        tippe("start_spielen")
        tippe("spiele_weiss")
        tippe("feld_e2")
        tippe("feld_e4")
        bis("zug_2")
        regel.onNodeWithTag("zug_1").assertExists()
        // Ziehen: g1 -> f3, ein Feld ist ein Achtel der Brettbreite
        regel.onNodeWithTag("brett").performTouchInput {
            val f = width / 8f
            down(androidx.compose.ui.geometry.Offset(6.5f * f, 7.5f * f))
            moveTo(androidx.compose.ui.geometry.Offset(6f * f, 6.5f * f))
            moveTo(androidx.compose.ui.geometry.Offset(5.5f * f, 5.5f * f))
            up()
        }
        bis("zug_3")
        regel.onNodeWithText("2. Sf3").assertExists()
    }

    @Test
    fun editorZeigtFehlerUndSperrtAnalyse() {
        starte()
        tippe("start_einrichten")
        bis("analysieren")
        regel.onNodeWithTag("analysieren").assertIsEnabled()
        regel.onNodeWithTag("werkzeug_RADIERER").performScrollTo().performClick()
        regel.onNodeWithTag("feld_e1").performScrollTo().performClick()
        regel.onNodeWithText("Der weiße König fehlt.").assertExists()
        regel.onNodeWithTag("analysieren").assertIsNotEnabled()
        regel.onNodeWithTag("palette_K").performScrollTo().performClick()
        regel.onNodeWithTag("feld_e1").performScrollTo().performClick()
        regel.onNodeWithTag("analysieren").performScrollTo().assertIsEnabled().performClick()
        bis("matt_zeigen")
    }

    @Test
    fun ungueltigeFenWirdErklaert() {
        starte()
        tippe("start_einrichten")
        regel.onNodeWithText("FEN einfügen").performScrollTo().performClick()
        regel.onNodeWithTag("fen_feld").performTextInput("quatsch")
        regel.onNodeWithTag("fen_ok").performClick()
        regel.onNode(hasText("Das ist keine gültige FEN", substring = true)).assertIsDisplayed()
    }

    @Test
    fun speichernLoeschenUndRueckgaengig() {
        val id = block { container.partien.fuegeGespeicherteEin("Testpartie", "1. e4 *") }
        starte()
        tippe("start_gespeichert")
        tippe("menue_$id")
        tippe("loeschen")
        regel.waitUntil(15_000) { block { container.partien.lade(id) } == null }
        regel.waitUntil(15_000) { regel.onAllNodes(hasText("Rückgängig")).fetchSemanticsNodes().isNotEmpty() }
        regel.onNodeWithText("Rückgängig").performClick()
        regel.waitUntil(15_000) { block { container.partien.gespeicherte().first() }.size == 1 }
        bis("partie_$id")
        regel.onNodeWithTag("partie_$id").performClick()
        bis("zug_1")
    }

    @Test
    fun einstellungenWerdenUebernommen() {
        starte()
        tippe("einstellungen")
        tippe("varianten_5")
        regel.onNodeWithTag("brettfarbe_BLAU").performScrollTo().performClick()
        regel.waitForIdle()
        check(container.einstellungen.aktuell.varianten == 5)
        check(container.einstellungen.aktuell.brettfarbe.name == "BLAU")
        regel.onNodeWithTag("lizenzen").performScrollTo().performClick()
        tippe("lizenz_0")
        regel.waitUntil(15_000) { regel.onAllNodes(hasText("GNU GENERAL PUBLIC LICENSE", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun editorEntwurfUebersteht_DasNeuaufbauen() {
        val pruefer = StateRestorationTester(regel)
        pruefer.setContent { SchachOberflaeche(container) }
        tippe("start_einrichten")
        regel.onNodeWithText("Brett leeren").performScrollTo().performClick()
        pruefer.emulateSavedInstanceStateRestore()
        bis("analysieren")
        regel.onNodeWithText("Der weiße König fehlt.").assertExists()
    }

    @Test
    fun stellungAusDerAnalyseBearbeiten() {
        val id = block { container.partien.fuegeGespeicherteEin("Testpartie", "1. e4 *") }
        starte()
        tippe("start_gespeichert")
        tippe("partie_$id")
        bis("zug_1") // erst dann ist das Menü bedienbar
        tippe("menue")
        tippe("bearbeiten")
        bis("analysieren")
    }
}
