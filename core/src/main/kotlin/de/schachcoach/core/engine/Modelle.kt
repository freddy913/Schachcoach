package de.schachcoach.core.engine

/** Engine-Bewertung, immer aus Sicht der Seite am Zug. */
sealed interface Wertung {
    data class Cp(val cp: Int) : Wertung
    /** Positiv: Seite am Zug setzt in [in_] Zügen matt. Negativ: sie wird mattgesetzt. 0: sie ist matt. */
    data class Matt(val in_: Int) : Wertung
}

data class Variante(val rang: Int, val wertung: Wertung, val tiefe: Int, val zuegeUci: List<String>)

data class Suchergebnis(val fen: String, val varianten: List<Variante>, val besterZug: String?, val abgebrochen: Boolean)

/**
 * Suchoptionen. Sind [tiefe], [mattIn] und [zeitMs] null, wird mit [STANDARD_ZEIT_MS] gesucht.
 * [maxZeitMs] begrenzt Tiefen- und Mattsuchen.
 */
data class Suchoptionen(
    val multiPv: Int = 3,
    val zeitMs: Long? = STANDARD_ZEIT_MS,
    val tiefe: Int? = null,
    val mattIn: Int? = null,
    val threads: Int = 1,
    val hashMb: Int = 64,
    val maxZeitMs: Long = 60_000,
) {
    init {
        require(multiPv in 1..256 && threads >= 1 && hashMb >= 1 && maxZeitMs > 0)
        require((zeitMs ?: 1) > 0 && (tiefe ?: 1) > 0 && (mattIn ?: 1) > 0)
    }
    companion object { const val STANDARD_ZEIT_MS = 1_500L }
}

/** Spielstärke der Engine als Gegner (Grenzen laut Stockfish 19). */
sealed interface Spielstaerke {
    data object Voll : Spielstaerke
    data class SkillLevel(val stufe: Int) : Spielstaerke { init { require(stufe in SKILL_BEREICH) { "Skill Level $SKILL_BEREICH" } } }
    data class Elo(val elo: Int) : Spielstaerke { init { require(elo in ELO_BEREICH) { "Elo $ELO_BEREICH" } } }
    companion object {
        val SKILL_BEREICH = 0..20
        val ELO_BEREICH = 1320..3190
    }
}

class EngineFehler(meldung: String, ursache: Throwable? = null) : Exception(meldung, ursache)

interface Engine {
    /**
     * Analysiert [fen]. Coroutine-Abbruch stoppt die Suche; [stopp] liefert das Zwischenergebnis.
     * Kommt [stopp] sofort, kann `varianten` leer sein: `varianten.isEmpty() && abgebrochen`
     * heißt „abgebrochen“, nicht „Partie zu Ende“.
     */
    suspend fun analysiere(fen: String, optionen: Suchoptionen = Suchoptionen(), fortschritt: (Suchergebnis) -> Unit = {}): Suchergebnis

    /** Zug der Engine als Gegner; null, wenn die Partie zu Ende ist. */
    suspend fun besterZug(fen: String, staerke: Spielstaerke = Spielstaerke.Voll, zeitMs: Long = 1_000): String?

    /** Löscht die Suchtabellen vor einer neuen Partie. */
    suspend fun neuesSpiel()

    fun stopp()
    fun beenden()
}
