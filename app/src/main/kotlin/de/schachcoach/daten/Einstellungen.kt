package de.schachcoach.daten

import android.content.Context
import de.schachcoach.core.engine.Spielstaerke
import de.schachcoach.core.engine.Suchoptionen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Darstellung { SYSTEM, HELL, DUNKEL }
enum class Brettfarbe(val hell: Long, val dunkel: Long) {
    HOLZ(0xFFEBD3AE, 0xFFAD7C53),
    GRUEN(0xFFE9E7D3, 0xFF73936A),
    BLAU(0xFFDEE4E8, 0xFF728CA3),
}

/** [staerke]: 0..20 = Skill Level der Engine als Gegner, [STAERKE_VOLL] = volle Stärke. */
data class Einstellungen(
    val suchzeitMs: Int = 1500,
    val threads: Int = 1,
    val hashMb: Int = 64,
    val varianten: Int = 3,
    val staerke: Int = 5,
    val darstellung: Darstellung = Darstellung.SYSTEM,
    val brettfarbe: Brettfarbe = Brettfarbe.HOLZ,
    val koordinaten: Boolean = true,
    val figurensymbole: Boolean = false,
    val sprache: Sprache = Sprache.DEUTSCH,
) {
    val spielstaerke: Spielstaerke
        get() = if (staerke >= STAERKE_VOLL) Spielstaerke.Voll else Spielstaerke.SkillLevel(staerke)

    fun suchoptionen(multiPv: Int = varianten) =
        Suchoptionen(multiPv = multiPv, zeitMs = suchzeitMs.toLong(), threads = threads, hashMb = hashMb)

    companion object {
        const val STAERKE_VOLL = 21
        val SUCHZEITEN = listOf(500, 1000, 1500, 3000, 5000, 10000)
        val HASH_GROESSEN = listOf(16, 32, 64, 128, 256)
    }
}

/** Kleine Einstellungsablage auf SharedPreferences. */
class EinstellungenSpeicher(context: Context) {
    private val ablage = context.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
    private val _werte = MutableStateFlow(lies())
    val werte: StateFlow<Einstellungen> = _werte.asStateFlow()
    val aktuell: Einstellungen get() = _werte.value

    fun aendere(f: (Einstellungen) -> Einstellungen) {
        val e = f(_werte.value)
        _werte.value = e
        ablage.edit()
            .putInt("suchzeit", e.suchzeitMs).putInt("threads", e.threads).putInt("hash", e.hashMb)
            .putInt("varianten", e.varianten).putInt("staerke", e.staerke)
            .putString("darstellung", e.darstellung.name).putString("brettfarbe", e.brettfarbe.name)
            .putBoolean("koordinaten", e.koordinaten).putBoolean("figurensymbole", e.figurensymbole)
            .putString("sprache", e.sprache.name)
            .apply()
    }

    private fun lies(): Einstellungen {
        val d = Einstellungen()
        return Einstellungen(
            suchzeitMs = ablage.getInt("suchzeit", d.suchzeitMs).coerceIn(100, 60_000),
            threads = ablage.getInt("threads", d.threads).coerceIn(1, 8),
            hashMb = ablage.getInt("hash", d.hashMb).coerceIn(16, 256),
            varianten = ablage.getInt("varianten", d.varianten).coerceIn(1, 5),
            staerke = ablage.getInt("staerke", d.staerke).coerceIn(0, Einstellungen.STAERKE_VOLL),
            darstellung = Darstellung.entries.firstOrNull { it.name == ablage.getString("darstellung", null) } ?: d.darstellung,
            brettfarbe = Brettfarbe.entries.firstOrNull { it.name == ablage.getString("brettfarbe", null) } ?: d.brettfarbe,
            koordinaten = ablage.getBoolean("koordinaten", d.koordinaten),
            figurensymbole = ablage.getBoolean("figurensymbole", d.figurensymbole),
            sprache = Sprache.entries.firstOrNull { it.name == ablage.getString("sprache", null) } ?: d.sprache,
        )
    }
}
