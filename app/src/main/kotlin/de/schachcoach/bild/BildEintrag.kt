package de.schachcoach.bild

import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.core.schach.FenErgebnis
import de.schachcoach.core.schach.StellungsFehler
import de.schachcoach.core.schach.Stellungsentwurf
import de.schachcoach.vision.Art
import de.schachcoach.vision.Erkennung
import de.schachcoach.vision.Meldung
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.Point

enum class Bildstatus { OFFEN, FERTIG, KEIN_BRETT, FEHLER }

/** Ein Bild samt Erkennung und Korrekturen. Wird als JSON gesichert. */
data class BildEintrag(
    val id: Int,
    val datei: String,
    val breite: Int,
    val hoehe: Int,
    val status: Bildstatus = Bildstatus.OFFEN,
    /** Vier Brettecken in Bildpixeln als x,y: oben-links, oben-rechts, unten-rechts, unten-links. */
    val ecken: List<Float> = emptyList(),
    /** Korrigierte Stellung (FEN, darf regelwidrig sein). */
    val fen: String = LEER,
    /** Vom Nutzer bewusst gewählt: „w“, „b“ oder null. */
    val zugrecht: String? = null,
    /** Unsichere Felder als Ordinalzahl von [Square]. */
    val unsicher: Set<Int> = emptySet(),
    val meldungen: Set<Meldung> = emptySet(),
    /** Drehung des Bildrasters in Grad; bei 180 steht Schwarz im Bild unten. */
    val drehung: Int = 0,
    /** Vorgabe des Nutzers bzw. der Kamera: true Foto, false Screenshot, null automatisch. */
    val foto: Boolean? = null,
    /** Der Brettfinder hielt das Bild für ein Foto. */
    val erkanntFoto: Boolean = false,
    /** Seit der letzten Erkennung von Hand geändert. */
    val korrigiert: Boolean = false,
) {
    val alsFoto: Boolean get() = foto ?: erkanntFoto

    val entwurf: Stellungsentwurf
        get() {
            val e = Stellungsentwurf.vonFen(fen) ?: Stellungsentwurf.leer()
            return when (zugrecht) {
                "w" -> e.mitZugrecht(Side.WHITE)
                "b" -> e.mitZugrecht(Side.BLACK)
                else -> e
            }
        }

    val platzierung: String get() = fen.substringBefore(' ')

    fun eckpunkte(): List<Point> = ecken.chunked(2).map { Point(it[0].toDouble(), it[1].toDouble()) }

    /** Rochaderechte, die erst durch diese Änderung möglich werden, kommen dazu; abgewählte bleiben aus. */
    fun mitEntwurf(e: Stellungsentwurf): BildEintrag {
        val neue = e.moeglicheRochaden() - entwurf.moeglicheRochaden()
        return copy(fen = neue.fold(e) { stand, recht -> stand.mitRochade(recht, true) }.toFen())
    }

    /** Hat der Nutzer gegenüber [alt] etwas geändert, das neues Lesen verwerfen würde? Zugrecht bleibt erhalten. */
    fun korrigiertGegenueber(alt: BildEintrag): Boolean =
        fen.split(' ').filterIndexed { i, _ -> i != 1 } != alt.fen.split(' ').filterIndexed { i, _ -> i != 1 } ||
            drehung != alt.drehung || unsicher != alt.unsicher

    fun mitZugrecht(seite: Side) =
        copy(zugrecht = if (seite == Side.WHITE) "w" else "b", fen = entwurf.mitZugrecht(seite).toFen())

    /** Gründe, die eine Analyse verhindern. Eine beendete Stellung darf man ansehen. */
    fun hindernisse(): List<StellungsFehler> {
        val p = entwurf.pruefe()
        return if (p is FenErgebnis.Fehler) p.gruende.filter { it != StellungsFehler.SPIEL_BEENDET } else emptyList()
    }

    val analysierbar: Boolean get() = zugrecht != null && status != Bildstatus.OFFEN && hindernisse().isEmpty()

    /** Stellung um 180 Grad drehen (falsch erkannte Ausrichtung). */
    fun gedreht(): BildEintrag {
        val alt = entwurf
        var neu = Stellungsentwurf.leer().mitZugrecht(alt.amZug)
        for ((feld, figur) in alt.felder) neu = neu.setze(spiegle(feld.ordinal), figur)
        return copy(
            fen = neu.rochadeAusGrundstellung().toFen(),
            unsicher = unsicher.map { 63 - it }.toSet(),
            meldungen = meldungen - Meldung.AUSRICHTUNG_UNSICHER,
            drehung = (drehung + 180) % 360,
        )
    }

    private fun spiegle(ordinal: Int): Square = Square.entries[63 - ordinal]

    /** Übernimmt ein Erkennungsergebnis; frühere Korrekturen dieses Bildes entfallen. */
    fun mit(e: Erkennung): BildEintrag {
        val gefunden = e.fen
        if (gefunden == null) {
            return copy(status = Bildstatus.KEIN_BRETT, ecken = vorgabeEcken(), fen = LEER, unsicher = emptySet(),
                meldungen = e.meldungen, drehung = 0, korrigiert = false)
        }
        val entwurf = Stellungsentwurf.vonFen(gefunden)!!.rochadeAusGrundstellung()
        return copy(
            status = Bildstatus.FERTIG,
            korrigiert = false,
            ecken = e.ecken.flatMap { listOf(it.x.toFloat(), it.y.toFloat()) },
            fen = (if (zugrecht == "b") entwurf.mitZugrecht(Side.BLACK) else entwurf).toFen(),
            unsicher = e.unsichereFelder.map { feldAusIndex(it).ordinal }.toSet(),
            meldungen = e.meldungen,
            drehung = e.drehung,
            erkanntFoto = e.art == Art.FOTO,
        )
    }

    /** Ecken mit etwas Abstand zum Rand, als Ausgangspunkt zum Ziehen. */
    fun vorgabeEcken(): List<Float> {
        val s = minOf(breite, hoehe) * 0.9f
        val x = (breite - s) / 2
        val y = (hoehe - s) / 2
        return listOf(x, y, x + s, y, x + s, y + s, x, y + s)
    }

    fun json() = JSONObject()
        .put("id", id).put("datei", datei).put("breite", breite).put("hoehe", hoehe)
        .put("status", status.name).put("ecken", JSONArray(ecken.map { it.toDouble() }))
        .put("fen", fen).put("zugrecht", zugrecht ?: "").put("unsicher", JSONArray(unsicher.toList()))
        .put("meldungen", JSONArray(meldungen.map { it.name })).put("drehung", drehung)
        .putOpt("foto", foto).put("erkanntFoto", erkanntFoto).put("korrigiert", korrigiert)

    companion object {
        const val LEER = "8/8/8/8/8/8/8/8 w - - 0 1"

        /** Index 0..63 in FEN-Reihenfolge (0 = a8) zu chesslib-Feld. */
        fun feldAusIndex(i: Int): Square = Square.entries[(7 - i / 8) * 8 + i % 8]

        fun aus(o: JSONObject): BildEintrag {
            fun zahlen(name: String) = o.getJSONArray(name)
            return BildEintrag(
                o.getInt("id"), o.getString("datei"), o.getInt("breite"), o.getInt("hoehe"),
                // Unbekannte Namen (anderer App-Stand) dürfen nicht abstürzen; das Bild wird dann neu gelesen.
                Bildstatus.entries.firstOrNull { it.name == o.getString("status") } ?: Bildstatus.OFFEN,
                zahlen("ecken").let { a -> List(a.length()) { a.getDouble(it).toFloat() } },
                o.getString("fen"), o.getString("zugrecht").ifEmpty { null },
                zahlen("unsicher").let { a -> List(a.length()) { a.getInt(it) }.toSet() },
                zahlen("meldungen").let { a ->
                    List(a.length()) { a.getString(it) }.mapNotNull { n -> Meldung.entries.firstOrNull { it.name == n } }.toSet()
                },
                o.getInt("drehung"),
                if (o.has("foto")) o.getBoolean("foto") else null, o.optBoolean("erkanntFoto"), o.optBoolean("korrigiert"),
            )
        }
    }
}
