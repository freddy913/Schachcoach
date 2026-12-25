package de.schachcoach

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import de.schachcoach.bild.BildEintrag
import de.schachcoach.bild.Bildstatus
import de.schachcoach.bild.KorrekturAnsicht
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KorrekturFUiTest {
    @get:Rule val regel = createComposeRule()
    private var gewaehlt: Boolean? = null

    private fun zeige(e: BildEintrag) {
        regel.setContent {
            var eintrag by remember { mutableStateOf(e) }
            KorrekturAnsicht(
                File("/nicht/vorhanden"), eintrag, { eintrag = it(eintrag) }, {}, {}, { gewaehlt = it }, einzelbild = true,
            )
        }
    }

    /** F6: Mit Korrekturen wird vor dem Umschalten gefragt. */
    @Test fun umschaltenFragtNachKorrekturen() {
        zeige(BildEintrag(1, "a", 400, 400, status = Bildstatus.FERTIG, korrigiert = true))
        regel.onNodeWithTag("art_foto").performClick()
        regel.waitForIdle()
        assertEquals(null, gewaehlt)
        regel.onNodeWithTag("neu_lesen").performClick()
        regel.waitForIdle()
        assertEquals(true, gewaehlt)
    }

    @Test fun ohneKorrekturenWirdSofortUmgeschaltet() {
        zeige(BildEintrag(1, "a", 400, 400, status = Bildstatus.FERTIG))
        regel.onNodeWithTag("art_foto").performClick()
        regel.waitForIdle()
        assertEquals(true, gewaehlt)
    }

    /** F15: Ohne gewähltes Zugrecht wird nicht das Zugrecht bemängelt. */
    @Test fun vorDerWahlWirdNachDemZugrechtGefragt() {
        zeige(BildEintrag(1, "a", 400, 400, status = Bildstatus.FERTIG, fen = "4k3/8/8/8/8/8/4R3/4K3 w - - 0 1"))
        regel.onNodeWithTag("grund").assertTextContains(
            ApplicationProvider.getApplicationContext<android.content.Context>().getString(R.string.korrektur_zugrecht_fehlt),
        )
    }
}
