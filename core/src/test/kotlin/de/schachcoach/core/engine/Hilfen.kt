package de.schachcoach.core.engine

/** Echtes Stockfish für die Tests; merkt sich den zuletzt gestarteten Prozess. */
class TestStarter : ProzessStarter {
    val pfad: String = System.getenv("STOCKFISH") ?: error("Umgebungsvariable STOCKFISH fehlt")
    var starts = 0
    var letzter: UciProzess? = null
    val befehle = java.util.Collections.synchronizedList(mutableListOf<String>())

    override fun starte(): UciProzess {
        val echt = BinaerStarter(pfad).starte()
        starts++
        return object : UciProzess by echt {
            override fun sende(zeile: String) { befehle += zeile; echt.sende(zeile) }
        }.also { letzter = it }
    }
}

val KURZ = Suchoptionen(zeitMs = 300, threads = 1, hashMb = 32)
