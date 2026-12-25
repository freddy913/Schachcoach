package de.schachcoach.daten

import android.content.Context
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.core.auswertung.PartieKennzahlen
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.feedback.Alternative
import de.schachcoach.core.feedback.Argument
import de.schachcoach.core.feedback.Aussage
import de.schachcoach.core.feedback.Einstufung
import de.schachcoach.core.feedback.ZugBewertung
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/**
 * Gespeichertes Ergebnis einer Partieauswertung. [signatur] beschreibt die ausgewerteten Züge;
 * ändert sich die Partie, gilt das Ergebnis nicht mehr. Alles Weitere berechnet
 * `Auswertungslogik.erstelle` ohne Engine aus [zuege] und [frueher].
 */
data class GespeicherteAuswertung(
    val signatur: String,
    val farbe: Nutzerfarbe,
    val frueher: List<PartieKennzahlen>,
    val zuege: List<ZugBewertung>,
)

/** Eine JSON-Datei je Partie; so braucht die Datenbank keine neuen Spalten. */
class AuswertungsSpeicher(context: Context) {
    private val ordner = File(context.filesDir, "auswertung")

    fun lade(id: Long): GespeicherteAuswertung? {
        val datei = File(ordner, "$id.json")
        if (!datei.exists()) return null
        return try {
            val o = JSONObject(datei.readText())
            GespeicherteAuswertung(
                o.getString("signatur"), Nutzerfarbe.valueOf(o.getString("farbe")),
                o.getJSONArray("frueher").objekte().map {
                    PartieKennzahlen(it.getDouble("g"), it.getInt("z"), it.getInt("p"), it.getInt("f"), it.getInt("u"))
                },
                o.getJSONArray("zuege").objekte().map(::zug),
            )
        } catch (_: JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun sichere(id: Long, a: GespeicherteAuswertung) {
        ordner.mkdirs()
        val o = JSONObject()
            .put("signatur", a.signatur).put("farbe", a.farbe.name)
            .put("frueher", JSONArray(a.frueher.map {
                JSONObject().put("g", it.genauigkeit).put("z", it.zuege).put("p", it.patzer).put("f", it.fehler)
                    .put("u", it.ungenauigkeiten)
            }))
            .put("zuege", JSONArray(a.zuege.map(::json)))
        val neu = File(ordner, "$id.json.neu")
        neu.writeText(o.toString())
        neu.renameTo(File(ordner, "$id.json"))
    }

    private fun JSONArray.objekte() = List(length()) { getJSONObject(it) }

    private fun json(b: ZugBewertung) = JSONObject()
        .put("fen", b.fenVor).put("uci", b.zugUci).put("san", b.san).put("seite", b.seite.name)
        .put("nr", b.zugNummer).put("e", b.einstufung.name).put("verlust", b.verlust)
        .put("vorher", b.gewinnVorher).put("nachher", b.gewinnNachher).put("genau", b.genauigkeit)
        .put("wv", json(b.wertungVorher)).putOpt("wn", b.wertungNachher?.let(::json))
        .put("aussagen", json(b.aussagen))
        .putOpt("alt", b.alternative?.let {
            JSONObject().put("uci", it.zugUci).put("san", it.san).put("warum", json(it.warum))
        })
        .putOpt("matt", b.mattVerpasst).put("einzig", b.einzigerZug).put("taktik", b.taktischerGewinn)
        .put("entw", b.entwickeltOderZentrum)

    private fun zug(o: JSONObject) = ZugBewertung(
        o.getString("fen"), o.getString("uci"), o.getString("san"), Side.valueOf(o.getString("seite")),
        o.getInt("nr"), Einstufung.valueOf(o.getString("e")), o.getDouble("verlust"), o.getDouble("vorher"),
        o.getDouble("nachher"), o.getDouble("genau"), wertung(o.getJSONObject("wv")),
        o.optJSONObject("wn")?.let(::wertung), aussagen(o.getJSONArray("aussagen")),
        o.optJSONObject("alt")?.let { Alternative(it.getString("uci"), it.getString("san"), aussagen(it.getJSONArray("warum"))) },
        if (o.has("matt")) o.getInt("matt") else null, o.getBoolean("einzig"), o.getBoolean("taktik"), o.getBoolean("entw"),
    )

    private fun json(w: Wertung) = when (w) {
        is Wertung.Cp -> JSONObject().put("cp", w.cp)
        is Wertung.Matt -> JSONObject().put("matt", w.in_)
    }

    private fun wertung(o: JSONObject): Wertung =
        if (o.has("cp")) Wertung.Cp(o.getInt("cp")) else Wertung.Matt(o.getInt("matt"))

    private fun json(liste: List<Aussage>) = JSONArray(liste.map { a ->
        val args = JSONObject()
        a.argumente.forEach { (name, wert) -> args.put(name, json(wert)) }
        JSONObject().put("s", a.schluessel).put("a", args)
    })

    private fun aussagen(a: JSONArray) = a.objekte().map { o ->
        val args = o.getJSONObject("a")
        Aussage(o.getString("s"), args.keys().asSequence().associateWith { argument(args.getJSONObject(it)) })
    }

    private fun json(a: Argument): JSONObject = when (a) {
        is Argument.Figur -> JSONObject().put("t", "figur").put("art", a.art.name).putOpt("feld", a.feld?.name)
        is Argument.Figuren -> JSONObject().put("t", "figuren").put("l", JSONArray(a.liste.map { json(it) }))
        is Argument.Zug -> JSONObject().put("t", "zug").put("san", a.san)
        is Argument.Zugfolge -> JSONObject().put("t", "folge").put("l", JSONArray(a.san))
        is Argument.Zahl -> JSONObject().put("t", "zahl").put("w", a.wert)
        is Argument.Feld -> JSONObject().put("t", "feld").put("feld", a.feld.name)
    }

    private fun argument(o: JSONObject): Argument = when (o.getString("t")) {
        "figur" -> figur(o)
        "figuren" -> Argument.Figuren(o.getJSONArray("l").objekte().map(::figur))
        "zug" -> Argument.Zug(o.getString("san"))
        "folge" -> o.getJSONArray("l").let { l -> Argument.Zugfolge(List(l.length()) { l.getString(it) }) }
        "zahl" -> Argument.Zahl(o.getInt("w"))
        else -> Argument.Feld(Square.valueOf(o.getString("feld")))
    }

    private fun figur(o: JSONObject) =
        Argument.Figur(PieceType.valueOf(o.getString("art")), if (o.has("feld")) Square.valueOf(o.getString("feld")) else null)
}
