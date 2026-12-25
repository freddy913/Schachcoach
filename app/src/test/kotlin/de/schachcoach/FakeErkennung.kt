package de.schachcoach

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import de.schachcoach.bild.Einlerndienst
import de.schachcoach.bild.Erkennungsdienst
import de.schachcoach.vision.Art
import de.schachcoach.vision.AusrichtungQuelle
import de.schachcoach.vision.Bilderkennung
import de.schachcoach.vision.Erkennung
import de.schachcoach.vision.Meldung
import kotlinx.coroutines.CompletableDeferred
import org.opencv.core.Point
import java.io.File

/** Liefert die vorbereiteten Erkennungen der Reihe nach. */
class FakeErkennung : Erkennungsdienst {
    val vorrat = ArrayDeque<Erkennung>()
    val eckenAufrufe = mutableListOf<List<Point>>()
    var aufrufe = 0
    var fehler = false
    var haengt: CompletableDeferred<Unit>? = null

    /** Die Vorgaben Foto/Screenshot der Aufrufe. */
    val fotoAufrufe = mutableListOf<Boolean?>()

    override suspend fun erkenne(datei: File, ecken: List<Point>?, istFoto: Boolean?): Erkennung {
        fotoAufrufe += istFoto
        check(datei.exists()) { "Bild fehlt" }
        haengt?.await()
        aufrufe++
        ecken?.let { eckenAufrufe += it }
        if (fehler) error("Erkennung absichtlich kaputt")
        return vorrat.removeFirst()
    }

    fun gib(vararg platzierungen: String) = platzierungen.forEach { vorrat += erkennung(it) }
}

fun klassen(platzierung: String): List<Int> = platzierung.substringBefore(' ').split('/').flatMap { reihe ->
    reihe.flatMap { z -> if (z.isDigit()) List(z.digitToInt()) { 0 } else listOf(" PNBRQKpnbrqk".indexOf(z)) }
}

/** [ecken] in Bildpixeln; [unsicher] in FEN-Indizes (0 = a8). */
fun erkennung(
    platzierung: String,
    unsicher: List<Int> = emptyList(),
    meldungen: Set<Meldung> = emptySet(),
    ecken: List<Point> = listOf(Point(20.0, 20.0), Point(380.0, 20.0), Point(380.0, 380.0), Point(20.0, 380.0)),
    drehung: Int = 0,
): Erkennung {
    val k = klassen(platzierung)
    return Erkennung(
        k, List(64) { if (it in unsicher) 0.4 else 0.99 }, unsicher, Bilderkennung.fen(k), drehung, 1.0,
        AusrichtungQuelle.entries.first(), meldungen, Bilderkennung.rochade(k), ecken, Art.SCREENSHOT, 1.0,
    )
}

fun keinBrett() = Erkennung(
    emptyList(), emptyList(), emptyList(), null, 0, 0.0, AusrichtungQuelle.entries.first(),
    setOf(Meldung.KEIN_BRETT), "-", emptyList(), null, 0.0,
)

/** Ein kariertes Testbild als Datei; die Adresse kann wie ein gewähltes Bild übergeben werden. */
fun testBild(breite: Int = 400, hoehe: Int = 400, name: String = "test${System.nanoTime()}.png"): Uri {
    val bild = Bitmap.createBitmap(breite, hoehe, Bitmap.Config.ARGB_8888)
    val c = Canvas(bild)
    c.drawColor(Color.DKGRAY)
    val stift = Paint()
    val feld = minOf(breite, hoehe) * 0.9f / 8
    for (y in 0..7) for (x in 0..7) {
        stift.color = if ((x + y) % 2 == 0) 0xFFEBD3AE.toInt() else 0xFFAD7C53.toInt()
        c.drawRect(20 + x * feld, 20 + y * feld, 20 + (x + 1) * feld, 20 + (y + 1) * feld, stift)
    }
    val datei = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, name)
    datei.outputStream().use { bild.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return Uri.fromFile(datei)
}

/** Einlernen ohne OpenCV und Modell. */
class FakeEinlerner : Einlerndienst {
    override var eingelernt = false
    var grundstellung = true
    var gelernt = 0

    override suspend fun findeEcken(datei: File): List<Point> =
        listOf(Point(20.0, 20.0), Point(380.0, 20.0), Point(380.0, 380.0), Point(20.0, 380.0))

    override suspend fun istGrundstellung(datei: File, ecken: List<Point>) = grundstellung

    override suspend fun lerneEin(fotos: List<Pair<File, List<Point>>>): Boolean {
        check(fotos.size == 2 && fotos.all { it.first.exists() && it.second.size == 4 })
        gelernt++
        eingelernt = true
        return true
    }

    override fun zuruecksetzen() {
        eingelernt = false
    }
}
