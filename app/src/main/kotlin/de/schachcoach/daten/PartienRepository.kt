package de.schachcoach.daten

import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.auswertung.PartieKennzahlen
import de.schachcoach.core.feedback.deutscheSan
import de.schachcoach.core.schach.GRUNDSTELLUNG_FEN
import de.schachcoach.core.schach.Pgn
import de.schachcoach.core.schach.Zugbaum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
        // NUL-Zeichen: keine Textdatei.
        if ('\u0000' in text) return 0 to 1
        val partien = withContext(Dispatchers.Default) {
            Pgn.import(text).map { p ->
                // Ohne Zug nur, wenn es eine fehlerfreie eigene Startstellung ist.
                p.baum?.stand?.takeIf {
                    it.wurzel.kinder.isNotEmpty() || it.startFen != GRUNDSTELLUNG_FEN && p.fehler.isEmpty()
                }?.let { Triple(it.tags, Pgn.export(it), p.fehler) }
            }
        }
        var fehlerhaft = 0
        val neu = mutableListOf<Partie>()
        val jetzt = uhr()
        for (p in partien) {
            if (p == null) {
                fehlerhaft++
                continue
            }
            if (p.third.isNotEmpty()) fehlerhaft++
            neu += Partie(titel = titel(neu.size + 1, p.first), pgn = p.second, erstellt = jetzt, geaendert = jetzt, gespeichert = true)
        }
        if (neu.isEmpty()) return 0 to maxOf(1, fehlerhaft)
        dao.fuegeAlleEin(neu)
        return neu.size to fehlerhaft
    }

    suspend fun lade(id: Long): Partie? = dao.lade(id)

    suspend fun sichere(id: Long, pgn: String, pfad: String, engineSeite: String?, gedreht: Boolean) {
        val jetzt = uhr()
        if (dao.sichere(id, pgn, pfad, engineSeite, gedreht, jetzt) == 0) {
            // Der Entwurf wurde inzwischen aufgeräumt, die Analyse ist aber noch offen.
            dao.fuegeEin(
                Partie(id = id, pgn = pgn, pfad = pfad, engineSeite = engineSeite, gedreht = gedreht, erstellt = jetzt, geaendert = jetzt)
            )
        }
    }

    /** Nimmt den Entwurf unter [titel] in die Liste auf. */
    suspend fun speichere(id: Long, titel: String) = dao.speichere(id, titel, uhr())

    suspend fun benenne(id: Long, titel: String) = dao.benenne(id, titel)

    /** Sucht in Titel, Tag-Werten und Zügen, ohne auf Groß- und Kleinschreibung zu achten. */
    fun gespeicherte(suche: String = ""): Flow<List<Partie>> {
        val begriff = suche.trim()
        if (begriff.isEmpty()) return dao.gespeicherte()
        return dao.gespeicherte().map { liste ->
            liste.filter { it.titel.contains(begriff, ignoreCase = true) || suchtext(it.pgn).contains(begriff, ignoreCase = true) }
        }.flowOn(Dispatchers.Default)
    }

    /** Löscht und liefert den Datensatz für „Rückgängig“. */
    suspend fun loesche(id: Long): Partie? {
        val alt = dao.lade(id) ?: return null
        dao.loesche(id)
        return alt
    }

    suspend fun stelleWiederHer(partie: Partie) {
        dao.fuegeEin(partie)
    }

    /** Zuletzt bearbeiteter Stand, ob Entwurf oder gespeichert. */
    suspend fun letzterEntwurf(): Partie? = dao.zuletztBearbeitet()

    /** Für die Partieauswertung: Kennzahlen speichern (null, wenn kein Nutzerzug bewertet wurde). */
    suspend fun setzeAuswertung(id: Long, farbe: Nutzerfarbe, k: PartieKennzahlen?) =
        dao.setzeAuswertung(id, farbe.name, k?.genauigkeit, k?.zuege, k?.patzer, k?.fehler, k?.ungenauigkeiten, uhr())

    /** Kennzahlen früher ausgewerteter Partien, älteste zuerst. */
    suspend fun fruehereKennzahlen(ausser: Long): List<PartieKennzahlen> {
        val selbst = dao.lade(ausser)
        val davor = dao.ausgewertete(ausser).filter {
            selbst == null || it.erstellt < selbst.erstellt || it.erstellt == selbst.erstellt && it.id < selbst.id
        }
        return davor.mapNotNull { p ->
            PartieKennzahlen(
                p.genauigkeit ?: return@mapNotNull null,
                p.bewerteteZuege ?: return@mapNotNull null,
                p.patzer ?: 0, p.fehler ?: 0, p.ungenauigkeiten ?: 0,
            )
        }
    }

    /** Tag-Werte und Zugtext, ohne die Tag-Namen. */
    private fun suchtext(pgn: String): String {
        val werte = TAG.findAll(pgn).joinToString("\n") { it.groupValues[1] }
        val zuege = pgn.replace(TAG, " ").replace(LEERRAUM, " ").trim()
        // Zusätzlich in deutscher Notation, wie die App sie anzeigt (Sf3 statt Nf3).
        val deutsch = zuege.split(' ').joinToString(" ", transform = ::deutscheSan)
        return werte + "\n" + zuege + "\n" + deutsch
    }

    private companion object {
        const val ENTWUERFE = 5
        val TAG = Regex("""\[\s*\w+\s+"((?:\\.|[^"\\])*)"\s*\]""")
        val LEERRAUM = Regex("""\s+""")
    }
}
