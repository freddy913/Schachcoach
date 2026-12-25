package de.schachcoach

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.daten.Darstellung
import de.schachcoach.ui.SchachOberflaeche
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

private const val PARTIE = "1. e4 e5 2. Nf3 Nc6 3. Bc4 (3. Bb5 a6 4. Ba4) Nf6 4. d3 Bc5 *"

/** Bildschirmfotos nach build/screens: hell, dunkel, quer, Schriftgröße 1,3. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule
    val regel = createComposeRule()

    private val engine = FakeEngine()
    private val container = testContainer(engine)

    private enum class Art(val qualifiers: String, val schrift: Float, val dunkel: Boolean) {
        HELL("de-rDE-w411dp-h891dp-xxhdpi", 1f, false),
        DUNKEL("de-rDE-w411dp-h891dp-xxhdpi", 1f, true),
        QUER("de-rDE-w891dp-h411dp-land-xxhdpi", 1f, false),
        GROSS("de-rDE-w360dp-h640dp-xhdpi", 1.3f, false),
    }

    private fun bis(tag: String) = regel.waitUntil(15_000) { regel.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun tippe(tag: String) {
        bis(tag)
        regel.onNodeWithTag(tag).performClick()
    }

    private fun foto(name: String) {
        regel.waitForIdle()
        regel.onAllNodes(androidx.compose.ui.test.isRoot())[0].captureRoboImage("build/screens/$name.png")
    }

    private fun dialogFoto(name: String) {
        regel.waitForIdle()
        regel.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/screens/$name.png")
    }

    private fun alles(art: Art) {
        RuntimeEnvironment.setQualifiers(art.qualifiers)
        container.einstellungen.aendere { it.copy(darstellung = if (art.dunkel) Darstellung.DUNKEL else Darstellung.HELL) }
        val partie = block { container.partien.fuegeGespeicherteEin("Italienisch gegen Anna", PARTIE) }
        regel.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, art.schrift)) {
                SchachOberflaeche(container)
            }
        }
        val s = art.name.lowercase()

        bis("start_bild")
        foto("${s}_1_start")

        tippe("start_einrichten")
        bis("analysieren")
        foto("${s}_2_editor")
        regel.onNodeWithTag("analysieren").performScrollTo()
        foto("${s}_2_editor_unten")
        regel.onNode(androidx.compose.ui.test.hasText("FEN einfügen")).performScrollTo().performClick()
        bis("fen_ok")
        regel.onNodeWithTag("fen_feld").performTextInput("8/8/8 quatsch")
        tippe("fen_ok")
        dialogFoto("${s}_2_fen_dialog")
        regel.onNode(androidx.compose.ui.test.hasText("Abbrechen")).performClick()
        zurueck()

        // Analyse mit Feedback: eigener schwacher Zug
        engine.gib(GRUNDSTELLUNG_FEN, Wertung.Cp(40) to "e2e4", Wertung.Cp(30) to "d2d4")
        engine.gib("rnbqkbnr/pppppppp/8/8/8/6P1/PPPPPP1P/RNBQKBNR b", Wertung.Cp(250) to "e7e5")
        tippe("start_spielen")
        bis("spiele_beide")
        dialogFoto("${s}_3_spielen_dialog")
        tippe("spiele_beide")
        tippe("feld_g2")
        tippe("feld_g4")
        bis("feedback")
        foto("${s}_3_feedback")
        regel.onNodeWithTag("feedback").performScrollTo()
        foto("${s}_3_feedback_text")
        regel.onNodeWithTag("hinweis_knopf").performScrollTo().performClick()
        bis("hinweis")
        regel.onNodeWithTag("hinweis").performScrollTo()
        foto("${s}_4_hinweis")
        zurueck()

        tippe("start_gespeichert")
        bis("partie_$partie")
        foto("${s}_5_liste")
        tippe("partie_$partie")
        bis("zug_1")
        foto("${s}_6_partie")
        regel.onNodeWithTag("zugliste").performScrollTo()
        foto("${s}_6_zugliste")
        zurueck()
        zurueck()

        val matt = "7k/8/5K2/8/8/8/8/6Q1 w - - 0 1"
        engine.gib(matt, Wertung.Matt(2) to "f6f7 h8h7 g1g7", Wertung.Cp(500) to "g1g2")
        val id = block { container.partien.neueStellung(matt) }
        block { container.partien.speichere(id, "Matt in zwei") }
        tippe("start_gespeichert")
        tippe("partie_$id")
        bis("matt_zeigen")
        regel.onNodeWithTag("matt_zeigen").performScrollTo().performClick()
        bis("matt_pause")
        tippe("matt_pause")
        regel.onNodeWithTag("matt_titel").performScrollTo()
        foto("${s}_7_matt")
        regel.onNodeWithTag("ab_hier").performScrollTo()
        foto("${s}_7_matt_unten")
        zurueck()
        zurueck()

        val umwandlung = block { container.partien.neueStellung("7k/P7/8/8/8/8/8/4K3 w - - 0 1") }
        block { container.partien.speichere(umwandlung, "Umwandlung") }
        tippe("start_gespeichert")
        tippe("partie_$umwandlung")
        tippe("feld_a7")
        tippe("feld_a8")
        bis("umwandlung_Q")
        dialogFoto("${s}_7_umwandlung")
        tippe("umwandlung_Q")
        zurueck()
        zurueck()

        tippe("einstellungen")
        bis("lizenzen")
        foto("${s}_8_einstellungen")
        regel.onNodeWithTag("lizenzen").performScrollTo()
        foto("${s}_8_einstellungen_unten")
        tippe("lizenzen")
        bis("lizenz_0")
        foto("${s}_9_lizenzen")
    }

    private fun zurueck() {
        regel.waitForIdle()
        regel.onNode(androidx.compose.ui.test.hasContentDescription("Zurück")).performClick()
        regel.waitForIdle()
    }

    @Test fun hell() = alles(Art.HELL)
    @Test fun dunkel() = alles(Art.DUNKEL)
    @Test fun quer() = alles(Art.QUER)
    @Test fun grosseSchrift() = alles(Art.GROSS)
}
