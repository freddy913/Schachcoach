package de.schachcoach.core.auswertung

import de.schachcoach.core.engine.Engine
import de.schachcoach.core.engine.EngineFehler
import de.schachcoach.core.engine.Suchergebnis
import de.schachcoach.core.engine.Suchoptionen
import de.schachcoach.core.engine.intern.*
import de.schachcoach.core.feedback.Nachpruefung
import de.schachcoach.core.feedback.ZugBewerter
import de.schachcoach.core.feedback.ZugBewertung
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

class PartieAuswerter(private val engine: Engine) {

    /**
     * Bewertet jede Stellung einmal. Abbruch über die Coroutine (oder [Engine.stopp]) wirft
     * [CancellationException].
     *
     * @param fortschritt (bewertete Halbzüge, Gesamtzahl)
     */
    suspend fun auswerte(
        partie: List<PartieZug>,
        farbe: Nutzerfarbe,
        optionen: Suchoptionen = Suchoptionen(zeitMs = 700),
        frueher: List<PartieKennzahlen> = emptyList(),
        fortschritt: (Int, Int) -> Unit = { _, _ -> },
    ): Auswertung {
        val speicher = HashMap<String, Suchergebnis?>()

        suspend fun suche(fen: String): Suchergebnis? {
            val schluessel = fen.split(" ").take(4).joinToString(" ")
            if (schluessel in speicher) return speicher[schluessel]
            coroutineContext.ensureActive()
            val b = brett(fen)
            val ergebnis = if (b.legalMoves().isEmpty()) null else engine.analysiere(fen, optionen).also {
                if (it.abgebrochen) throw CancellationException("Auswertung angehalten")
                if (it.varianten.isEmpty()) throw EngineFehler("Engine lieferte keine Bewertung für $fen")
            }
            speicher[schluessel] = ergebnis
            return ergebnis
        }

        val bewertungen = mutableListOf<ZugBewertung>()
        fortschritt(0, partie.size)
        for ((i, halbzug) in partie.withIndex()) {
            val b = brett(halbzug.fen)
            val z = requireNotNull(b.zugVonUci(halbzug.zugUci)) { "Halbzug ${i + 1}: ${halbzug.zugUci} ist illegal" }
            val vor = requireNotNull(suche(halbzug.fen))
            val nach = suche(b.nach(z).fen)
            val voriger = partie.getOrNull(i - 1)?.let { ZugBewerter.schlag(it.fen, it.zugUci) }
            // Die lange Suche der Nachprüfung geht bewusst am Zwischenspeicher vorbei.
            bewertungen += Nachpruefung.bewerte(engine, halbzug.fen, halbzug.zugUci, vor, nach, voriger, optionen)
            fortschritt(i + 1, partie.size)
        }
        return Auswertungslogik.erstelle(bewertungen, farbe, frueher)
    }
}
