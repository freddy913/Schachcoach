package de.schachcoach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.feedback.Argument
import de.schachcoach.core.feedback.Aussage
import de.schachcoach.core.feedback.DeutscheTexte
import de.schachcoach.ui.feedbackTextIds
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals

/** Schlägt fehl, wenn tools/texte_erzeugen.py nach einer Textänderung in core nicht lief. */
@RunWith(RobolectricTestRunner::class)
class FeedbackTexteTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun alleSchluesselSindAlsRessourceVorhanden() {
        assertEquals(DeutscheTexte.vorlagen.keys, feedbackTextIds.keys)
    }

    @Test
    fun ressourcentexteEntsprechenDenVorlagen() {
        for ((schluessel, vorlage) in DeutscheTexte.vorlagen) {
            assertEquals(vorlage, context.getString(feedbackTextIds.getValue(schluessel)), schluessel)
        }
    }

    @Test
    fun textquelleDerAppFuelltPlatzhalter() {
        val a = Aussage(
            "gut.fesselung",
            mapOf(
                "figur" to Argument.Figur(PieceType.BISHOP, Square.B5),
                "ziel" to Argument.Figur(PieceType.KNIGHT, Square.C6),
                "hinter" to Argument.Figur(PieceType.KING, Square.E8),
            ),
        )
        assertEquals(DeutscheTexte.text(a), testContainer().textquelle.text(a))
    }
}
