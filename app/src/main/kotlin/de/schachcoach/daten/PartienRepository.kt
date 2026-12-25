package de.schachcoach.daten

import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.auswertung.PartieKennzahlen
import de.schachcoach.core.schach.Pgn
import de.schachcoach.core.schach.Zugbaum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Zugriff auf gespeicherte Partien, Stellungen und den laufenden Stand. */
class PartienRepository(private val dao: PartieDao, private val uhr: () -> Long = System::currentTimeMillis) {

    /** Legt einen Entwurf für eine geprüfte FEN an. */
    suspend fun neueStellung(fen: String, engineSeite: String? = null, gedreht: Boolean = false): Long {
        val pgn = withContext(Dispatchers.Default) { Pgn.export(Zugbaum(fen)) }
        return neuerEntwurf(pgn, engineSeite = engineSeite, gedreht = gedreht)
    }

    /** Legt einen Entwurf aus PGN an; null, wenn das PGN keine lesbare Partie enthält. */
    suspend fun neuAusPgn(pgn: String): Long? {
        val gueltig = withContext(Dispatchers.Default) { Pgn.import(pgn).firstOrNull()?.baum?.let { Pgn.export(it) } }
        return gueltig?.let { neuerEntwurf(it) }
    }

    private suspend fun neuerEntwurf(pgn: String, engineSeite: String? = null, gedreht: Boolean = false): Long {
        val jetzt = uhr()
        val id = dao.fuegeEin(
            Partie(pgn = pgn, erstellt = jetzt, geaendert = jetzt, engineSeite = engineSeite, gedreht = gedreht)
        )
        // Ein paar ältere Entwürfe bleiben, weil sie noch im Zurück-Stapel liegen können.
        dao.raeumeEntwuerfeAuf(ENTWUERFE)
        return id
    }

    /** Legt eine fertige Partie direkt in die Liste (z. B. aus mehreren Bildern oder einem Import). */
    suspend fun fuegeGespeicherteEin(titel: String, pgn: String): Long {
        val jetzt = uhr()
        return dao.fuegeEin(Partie(titel = titel, pgn = pgn, erstellt = jetzt, geaendert = jetzt, gespeichert = true))
    }

    /** Liest eine PGN-Datei und speichert alle lesbaren Partien. Rückgabe: (übernommen, mit Fehlern). */
    suspend fun importiere(text: String, titel: (Int, Map<String, String>) -> String): Pair<Int, Int> {
        val partien = withContext(Dispatchers.Default) {
            Pgn.import(text).map { p -> p.baum?.let { Triple(it.tags, Pgn.export(it), p.fehler) } }
        }
        var gut = 0
        var fehlerhaft = 0
        for (p in partien) {
            if (p == null) {
                fehlerhaft++
                continue
            }
            gut++
            if (p.third.isNotEmpty()) fehlerhaft++
            fuegeGespeicherteEin(titel(gut, p.first), p.second)
        }
        return gut to fehlerhaft
    }

    suspend fun lade(id: Long): Partie? = dao.lade(id)

    suspend fun sichere(id: Long, pgn: String, pfad: String, engineSeite: String?, gedreht: Boolean) =
        dao.sichere(id, pgn, pfad, engineSeite, gedreht, uhr())

    /** Nimmt den Entwurf unter [titel] in die Liste auf. */
    suspend fun speichere(id: Long, titel: String) = dao.speichere(id, titel, uhr())

    suspend fun benenne(id: Long, titel: String) = dao.benenne(id, titel)

    fun gespeicherte(suche: String = ""): Flow<List<Partie>> =
        dao.gespeicherte(suche.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"))

    /** Löscht und liefert den Datensatz für „Rückgängig“. */
    suspend fun loesche(id: Long): Partie? {
        val alt = dao.lade(id) ?: return null
        dao.loesche(id)
        return alt
    }

    suspend fun stelleWiederHer(partie: Partie) {
        dao.fuegeEin(partie)
    }

    suspend fun letzterEntwurf(): Partie? = dao.letzterEntwurf()

    /** Für die Partieauswertung: Kennzahlen speichern (null, wenn kein Nutzerzug bewertet wurde). */
    suspend fun setzeAuswertung(id: Long, farbe: Nutzerfarbe, k: PartieKennzahlen?) =
        dao.setzeAuswertung(id, farbe.name, k?.genauigkeit, k?.zuege, k?.patzer, k?.fehler, k?.ungenauigkeiten, uhr())

    /** Kennzahlen früher ausgewerteter Partien, älteste zuerst. */
    suspend fun fruehereKennzahlen(ausser: Long): List<PartieKennzahlen> = dao.ausgewertete(ausser).mapNotNull { p ->
        PartieKennzahlen(
            p.genauigkeit ?: return@mapNotNull null,
            p.bewerteteZuege ?: return@mapNotNull null,
            p.patzer ?: 0, p.fehler ?: 0, p.ungenauigkeiten ?: 0,
        )
    }

    private companion object {
        const val ENTWUERFE = 5
    }
}
