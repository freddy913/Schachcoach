package de.schachcoach

import android.content.res.Configuration
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import de.schachcoach.core.feedback.Aussage
import de.schachcoach.daten.Sprache
import de.schachcoach.daten.Sprachwahl
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Auch auf einem englisch eingestellten Gerät ist die App deutsch, solange man nichts anderes wählt. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class SpracheTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private fun bisText(text: String) = regel.waitUntil(15_000) { regel.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun deutschIstStandardUndEnglischWaehlbar() {
        val app = ApplicationProvider.getApplicationContext<SchachApp>()
        // Das Gerät steht auf Englisch, die App trotzdem auf Deutsch.
        assertEquals("Back", app.getString(R.string.zurueck))
        assertEquals("Zurück", Sprachwahl.mit(app).getString(R.string.zurueck))
        assertEquals("Patzer", app.container.textquelle.text(Aussage("einstufung.patzer")))

        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            bisText(Sprachwahl.mit(app).getString(R.string.start_bild))
            szene.onActivity { assertEquals("Zurück", it.getString(R.string.zurueck)) }
            regel.onNodeWithTag("einstellungen").performClick()
            bisText("Sprache")
            regel.onNodeWithTag("sprache_ENGLISCH").performScrollTo().performClick()
            bisText("Language")
            szene.onActivity { assertEquals("Back", it.getString(R.string.zurueck)) }
            assertEquals(Sprache.ENGLISCH, app.container.einstellungen.aktuell.sprache)
            // Die Begründungstexte gibt es bisher nur auf Deutsch (translatable="false").
            assertEquals("Patzer", app.container.textquelle.text(Aussage("einstufung.patzer")))
            regel.onNodeWithTag("sprache_DEUTSCH").performScrollTo().performClick()
            bisText("Sprache")
        }
    }
}

/** Die Sprachwahl darf die Schriftgröße und den Dunkelmodus des Geräts nicht überschreiben. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp-night-xxhdpi", fontScale = 1.3f)
class SpracheGeraetTest {
    @Test
    fun schriftgroesseUndDunkelBleiben() {
        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            szene.onActivity {
                val k = it.resources.configuration
                assertEquals("de", k.locales[0].language)
                assertEquals(1.3f, k.fontScale)
                assertEquals(Configuration.UI_MODE_NIGHT_YES, k.uiMode and Configuration.UI_MODE_NIGHT_MASK)
            }
        }
    }
}
