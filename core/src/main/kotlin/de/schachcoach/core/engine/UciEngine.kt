package de.schachcoach.core.engine

import de.schachcoach.core.engine.intern.brett
import java.io.IOException
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Wartezeiten des UCI-Clients in Millisekunden. */
data class UciZeiten(val start: Long = 15_000, val stopp: Long = 5_000, val puffer: Long = 5_000)

/**
 * UCI-Client. Es läuft höchstens eine Suche gleichzeitig. Stürzt der Prozess ab, wirft der laufende
 * Aufruf [EngineFehler]; der nächste Aufruf startet neu.
 */
class UciEngine(private val starter: ProzessStarter, private val zeiten: UciZeiten = UciZeiten()) : Engine {

    /** Ein Befehl, auf dessen Abschlusszeile gewartet wird. */
    private class Auftrag(val istEnde: (String) -> Boolean) {
        val zeilen = Channel<String>(Channel.UNLIMITED)
        val ende = CompletableDeferred<String>()
    }

    private class Verbindung(val prozess: UciProzess) {
        @Volatile var auftrag: Auftrag? = null
        @Volatile var tot = false
        val optionen = HashMap<String, String>()

        fun lies() = thread(isDaemon = true, name = "uci-leser") {
            try {
                while (true) {
                    val z = prozess.liesZeile() ?: break
                    val a = auftrag ?: continue
                    a.zeilen.trySend(z)
                    if (a.istEnde(z)) {
                        auftrag = null
                        a.ende.complete(z)
                        a.zeilen.close()
                    }
                }
            } catch (_: IOException) {
            } finally {
                tot = true
                auftrag?.let { abbrechen(it) }
            }
        }

        fun abbrechen(a: Auftrag) {
            val f = EngineFehler("Engine-Prozess wurde unerwartet beendet")
            a.ende.completeExceptionally(f)
            a.zeilen.close(f)
        }

        @Synchronized
        fun sende(zeile: String) {
            try {
                prozess.sende(zeile)
            } catch (e: IOException) {
                tot = true
                throw EngineFehler("Befehl an die Engine fehlgeschlagen", e)
            }
        }
    }

    /** Zustand der laufenden Suche für [stopp]. */
    private class Suche {
        var gestartet: Verbindung? = null
        var stoppGewuenscht = false
    }

    /**
     * Sammelt MultiPV-Zeilen. Bricht die Zeit mitten in einer Iteration ab (oder fehlt eine Zeile,
     * weil sie nur eine Schranke war), kann derselbe Zug auf zwei Rängen stehen. Dann zählt die
     * tiefere Zeile, und der frei gewordene Platz wird mit der letzten Zeile eines anderen Zugs gefüllt.
     */
    private class Varianten(private val anzahl: Int) {
        private val jeRang = sortedMapOf<Int, Variante>()
        private val jeZug = LinkedHashMap<String, Variante>()

        fun nimm(v: Variante) {
            jeRang[v.rang] = v
            jeZug[v.zuegeUci.first()] = v
        }

        fun liste(bester: String?): List<Variante> {
            val aktuell = jeRang.values.map { jeZug.getValue(it.zuegeUci.first()) }.distinct()
            val rest = jeZug.values.filter { it !in aktuell }.sortedByDescending { it.tiefe }
            return (aktuell + rest.take(maxOf(0, anzahl - aktuell.size)))
                // bestmove zuerst, danach nach Wertung.
                .sortedWith(compareByDescending<Variante> { it.zuegeUci.first() == bester }.thenByDescending { guete(it.wertung) })
                .mapIndexed { i, x -> x.copy(rang = i + 1) }
        }

        private fun guete(w: Wertung): Int = when (w) {
            is Wertung.Cp -> w.cp
            is Wertung.Matt -> if (w.in_ > 0) 1_000_000 - w.in_ else -1_000_000 - w.in_
        }
    }

    private val mutex = Mutex()
    @Volatile private var verbindung: Verbindung? = null
    /** Schützt [verbindung], [imStart] und [generation] gegen ein gleichzeitiges [beenden]. */
    private val sperre = Any()
    private var imStart: Verbindung? = null
    private var generation = 0
    @Volatile private var aktuelleSuche: Suche? = null

    override suspend fun analysiere(fen: String, optionen: Suchoptionen, fortschritt: (Suchergebnis) -> Unit): Suchergebnis =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val b = brett(fen)
                if (b.legalMoves().isEmpty()) return@withContext Suchergebnis(fen, emptyList(), null, false)
                val suche = Suche().also { aktuelleSuche = it }
                try {
                    val v = bereit()
                    setze(v, optionen.threads, optionen.hashMb, optionen.multiPv, Spielstaerke.Voll)
                    v.sende("position fen ${b.fen}")
                    val befehl = StringBuilder("go")
                    optionen.tiefe?.let { befehl.append(" depth $it") }
                    optionen.mattIn?.let { befehl.append(" mate $it") }
                    val zeit = optionen.zeitMs
                        ?: if (optionen.tiefe == null && optionen.mattIn == null) Suchoptionen.STANDARD_ZEIT_MS else null
                    zeit?.let { befehl.append(" movetime $it") }
                    val max = if (zeit != null) zeit + zeiten.puffer else optionen.maxZeitMs
                    val sammlung = Varianten(minOf(optionen.multiPv, b.legalMoves().size))
                    val ende = fuehreAus(v, befehl.toString(), { it.startsWith("bestmove") }, max, suche) { zeile ->
                        val var_ = UciParser.info(zeile) ?: return@fuehreAus
                        sammlung.nimm(var_)
                        fortschritt(Suchergebnis(fen, sammlung.liste(null), null, false))
                    }
                    val bester = UciParser.besterZug(ende)
                    Suchergebnis(fen, sammlung.liste(bester), bester, synchronized(suche) { suche.stoppGewuenscht })
                } finally {
                    aktuelleSuche = null
                }
            }
        }

    override suspend fun besterZug(fen: String, staerke: Spielstaerke, zeitMs: Long): String? = mutex.withLock {
        withContext(Dispatchers.IO) {
            require(zeitMs > 0)
            val b = brett(fen)
            if (b.legalMoves().isEmpty()) return@withContext null
            val suche = Suche().also { aktuelleSuche = it }
            try {
                val v = bereit()
                setze(v, null, null, 1, staerke)
                v.sende("position fen ${b.fen}")
                val ende = fuehreAus(v, "go movetime $zeitMs", { it.startsWith("bestmove") }, zeitMs + zeiten.puffer, suche) {}
                UciParser.besterZug(ende)
            } finally {
                aktuelleSuche = null
            }
        }
    }

    override suspend fun neuesSpiel() = mutex.withLock {
        withContext(Dispatchers.IO) {
            val v = bereit()
            v.sende("ucinewgame")
            warteBereit(v)
        }
    }

    override fun stopp() {
        val s = aktuelleSuche ?: return
        synchronized(s) {
            s.stoppGewuenscht = true
            try { s.gestartet?.sende("stop") } catch (_: EngineFehler) {}
        }
    }

    /** Beendet den Prozess. Eine laufende Suche endet mit [EngineFehler]; spätere Aufrufe starten neu. */
    override fun beenden() {
        val offene = synchronized(sperre) {
            generation++
            listOfNotNull(verbindung, imStart).also {
                verbindung = null
                imStart = null
            }
        }
        for (v in offene) {
            try { v.sende("quit") } catch (_: EngineFehler) {}
            v.prozess.zerstoere()
        }
    }

    private fun verwerfen(v: Verbindung) {
        v.tot = true
        v.prozess.zerstoere()
        if (verbindung === v) verbindung = null
    }

    /** Liefert eine laufende, initialisierte Verbindung und startet bei Bedarf neu. */
    private suspend fun bereit(): Verbindung {
        verbindung?.let { if (!it.tot && it.prozess.lebt) return it else verwerfen(it) }
        val stand = synchronized(sperre) { generation }
        val prozess = try {
            starter.starte()
        } catch (e: IOException) {
            throw EngineFehler("Engine konnte nicht gestartet werden", e)
        }
        val v = Verbindung(prozess)
        v.lies()
        try {
            synchronized(sperre) {
                if (stand != generation) throw EngineFehler("Engine wurde während des Starts beendet")
                imStart = v
            }
            fuehreAus(v, "uci", { it.trim() == "uciok" }, zeiten.start, null) {}
            warteBereit(v)
            synchronized(sperre) {
                if (stand != generation) throw EngineFehler("Engine wurde während des Starts beendet")
                verbindung = v
                imStart = null
            }
        } catch (t: Throwable) {
            synchronized(sperre) { if (imStart === v) imStart = null }
            verwerfen(v)
            throw t
        }
        return v
    }

    private suspend fun warteBereit(v: Verbindung) {
        fuehreAus(v, "isready", { it.trim() == "readyok" }, zeiten.start, null) {}
    }

    private suspend fun setze(v: Verbindung, threads: Int?, hash: Int?, multiPv: Int, staerke: Spielstaerke) {
        var geaendert = false
        fun option(name: String, wert: String) {
            if (v.optionen[name] != wert) {
                v.sende("setoption name $name value $wert")
                v.optionen[name] = wert
                geaendert = true
            }
        }
        threads?.let { option("Threads", "$it") }
        hash?.let { option("Hash", "$it") }
        option("MultiPV", "$multiPv")
        option("Skill Level", "${(staerke as? Spielstaerke.SkillLevel)?.stufe ?: 20}")
        option("UCI_LimitStrength", "${staerke is Spielstaerke.Elo}")
        if (staerke is Spielstaerke.Elo) option("UCI_Elo", "${staerke.elo}")
        if (geaendert) warteBereit(v)
    }

    /**
     * Sendet [befehl] und verarbeitet Zeilen bis zur Abschlusszeile. Bei Zeitüberschreitung, Abbruch
     * oder Fehler wird `stop` gesendet und auf den Abschluss gewartet; bleibt er aus, wird der Prozess beendet.
     */
    private suspend fun fuehreAus(
        v: Verbindung,
        befehl: String,
        istEnde: (String) -> Boolean,
        maxMs: Long,
        suche: Suche?,
        zeile: (String) -> Unit,
    ): String {
        val a = Auftrag(istEnde)
        v.auftrag = a
        if (v.tot) v.abbrechen(a)
        try {
            v.sende(befehl)
            if (suche != null) synchronized(suche) {
                suche.gestartet = v
                if (suche.stoppGewuenscht) v.sende("stop")
            }
            val fertig = withTimeoutOrNull(maxMs) {
                for (z in a.zeilen) zeile(z)
                a.ende.await()
            }
            if (fertig != null) return fertig
            v.sende("stop")
            val spaet = withTimeoutOrNull(zeiten.stopp) { a.ende.await() }
                ?: throw EngineFehler("Zeitlimit: Engine antwortet nicht auf '$befehl'")
            while (true) zeile(a.zeilen.tryReceive().getOrNull() ?: break)
            return spaet
        } catch (t: Throwable) {
            withContext(NonCancellable) { raeumeAuf(v, a) }
            throw t
        } finally {
            if (suche != null) synchronized(suche) { suche.gestartet = null }
        }
    }

    private suspend fun raeumeAuf(v: Verbindung, a: Auftrag) {
        val sauber = try {
            v.sende("stop")
            withTimeoutOrNull(zeiten.stopp) { a.ende.await() } != null
        } catch (e: CancellationException) {
            throw e
        } catch (_: EngineFehler) {
            false
        }
        if (!sauber) verwerfen(v)
    }
}
