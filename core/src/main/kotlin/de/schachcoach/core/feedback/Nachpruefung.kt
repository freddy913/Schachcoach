package de.schachcoach.core.feedback

import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.engine.Engine
import de.schachcoach.core.engine.EngineFehler
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Suchoptionen
import de.schachcoach.core.engine.intern.*
import kotlin.coroutines.cancellation.CancellationException

/** Wie [ZugBewerter.bewerte], sichert aber Matt-Vorwürfe mit einer längeren Suche ab. */
object Nachpruefung {
    private const val MINDESTZEIT_MS = 3_000L

    /**
     * Ergäbe die Bewertung ein verpasstes oder langsameres Matt, wird die Stellung nach dem Zug
     * einmal länger gesucht und neu bewertet. Die App muss diese Funktion auch für Live-Feedback nehmen.
     * Abbruch über die Coroutine oder [Engine.stopp] wirft [CancellationException].
     *
     * @param optionen die Optionen der normalen Suche
     */
    suspend fun bewerte(
        engine: Engine,
        fenVor: String,
        zugUci: String,
        vor: Suchergebnis,
        nach: Suchergebnis?,
        vorigerSchlag: Pair<Square, PieceType>? = null,
        optionen: Suchoptionen = Suchoptionen(),
    ): ZugBewertung {
        val erste = ZugBewerter.bewerte(fenVor, zugUci, vor, nach, vorigerSchlag)
        if (erste.mattVerpasst == null && erste.aussagen.none { it.schluessel == "matt.laenger" }) return erste
        val b = brett(fenVor)
        val danach = b.nach(b.zugVonUci(zugUci)!!)
        // Patt und totes Material bleiben auch bei längerer Suche ohne Matt.
        if (danach.legalMoves().isEmpty() || danach.isInsufficientMaterial) return erste
        val zeit = maxOf(4 * (optionen.zeitMs ?: Suchoptionen.STANDARD_ZEIT_MS), MINDESTZEIT_MS)
        val lang = engine.analysiere(danach.fen, optionen.copy(multiPv = 1, zeitMs = zeit, tiefe = null, mattIn = null))
        if (lang.abgebrochen) throw CancellationException("Nachprüfung angehalten")
        if (lang.varianten.isEmpty()) throw EngineFehler("Engine lieferte keine Bewertung für ${danach.fen}")
        return ZugBewerter.bewerte(fenVor, zugUci, vor, lang, vorigerSchlag)
    }
}
