package de.schachcoach

import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import de.schachcoach.bild.BildEintrag
import de.schachcoach.bild.Bildspeicher
import de.schachcoach.bild.EckenAnsicht
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KorrekturVTest {
    @get:Rule val regel = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** V10: Beim Verkleinern sehr schmaler Bilder bleibt jede Kante mindestens 1 px. */
    @Test fun sehrSchmaleBilderWerdenGeladen() {
        for ((b, h) in listOf(1 to 5000, 5000 to 1)) {
            val ziel = File(context.cacheDir, "schmal_$b")
            val bild = assertNotNull(Bildspeicher.importiere(context, testBild(b, h), ziel), "$b x $h")
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(File(ziel, bild.name).path, o)
            assertEquals(if (b == 1) 1 to 1600 else 1600 to 1, o.outWidth to o.outHeight)
        }
    }

    private fun ecken(werte: List<Float>): Int {
        var uebernommen = 0
        val datei = File(context.cacheDir, "fehlt.jpg")   // gibt es nicht; nichts im Projektordner anlegen
        val eintrag = BildEintrag(1, datei.name, 400, 400, ecken = werte)
        regel.setContent { EckenAnsicht(datei, eintrag, { uebernommen++ }, {}) }
        regel.onNodeWithTag("ecken_ok").performClick()
        regel.waitForIdle()
        return uebernommen
    }

    /** V9: Ecken auf einer Linie werden nicht übernommen. */
    @Test fun ungueltigeEckenWerdenNichtUebernommen() {
        assertEquals(0, ecken(listOf(20f, 20f, 200f, 20f, 380f, 20f, 100f, 20f)))
        regel.onNodeWithTag("ecken_ungueltig").assertIsDisplayed()
    }

    @Test fun gueltigeEckenWerdenUebernommen() {
        assertEquals(1, ecken(listOf(20f, 20f, 380f, 20f, 380f, 380f, 20f, 380f)))
    }
}
