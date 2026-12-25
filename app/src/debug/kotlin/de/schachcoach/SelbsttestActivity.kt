package de.schachcoach

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import de.schachcoach.core.feedback.Argument
import de.schachcoach.core.feedback.Aussage
import de.schachcoach.core.feedback.DeutscheTexte
import de.schachcoach.core.schach.Pgn
import de.schachcoach.core.schach.Zugbaum
import org.opencv.android.OpenCVLoader
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/** Nur in der Debug-Version: prüft die größten technischen Risiken (inkl. Regex unter ICU) direkt auf dem Gerät (Logcat-Tag SELBSTTEST). */
class SelbsttestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply { setPadding(32, 120, 32, 32) }
        setContentView(text)
        thread {
            val zeilen = listOf("Stockfish" to ::stockfish, "OpenCV" to ::opencv, "LiteRT" to ::litert,
                "PGN" to ::pgn, "Textquelle" to ::textquelle).map { (name, probe) ->
                val ergebnis = runCatching { "OK: " + probe() }.getOrElse { "FEHLER: $it" }
                Log.i("SELBSTTEST", "$name $ergebnis")
                "$name\n$ergebnis"
            }
            runOnUiThread { text.text = zeilen.joinToString("\n\n") }
        }
    }

    private fun stockfish(): String {
        val datei = File(applicationInfo.nativeLibraryDir, "libstockfish.so")
        val p = ProcessBuilder(datei.path).redirectErrorStream(true).start()
        try {
            p.outputStream.bufferedWriter().apply {
                write("uci\nposition fen 6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1\ngo depth 8\n"); flush()
            }
            var name = ""; var letzte = ""
            p.inputStream.bufferedReader().lineSequence().forEach { z ->
                if (z.startsWith("id name")) name = z
                if (z.startsWith("info depth")) letzte = z.take(80)
                if (z.startsWith("bestmove")) return "$name | $letzte | $z"
            }
            return "kein bestmove, exit ${p.waitFor()}"
        } finally { p.destroy() }
    }

    private fun opencv(): String {
        check(OpenCVLoader.initLocal()) { "initLocal false" }
        val a = Mat(64, 64, CvType.CV_8UC3, Scalar(10.0, 20.0, 30.0)); val g = Mat()
        Imgproc.cvtColor(a, g, Imgproc.COLOR_RGB2GRAY)
        return Core.VERSION + " Mittel " + Core.mean(g).`val`[0]
    }

    private fun litert(): String {
        val daten = assets.open("figuren_screenshot.tflite").readBytes()
        val puffer = ByteBuffer.allocateDirect(daten.size).order(ByteOrder.nativeOrder()).put(daten).apply { rewind() }
        Interpreter(puffer, Interpreter.Options().setNumThreads(2)).use { i ->
            i.resizeInput(0, intArrayOf(64, 64, 64, 3))
            val ein = ByteBuffer.allocateDirect(64 * 64 * 64 * 3 * 4).order(ByteOrder.nativeOrder())
            val aus = Array(64) { FloatArray(13) }
            val t = System.nanoTime(); i.run(ein, aus)
            return "64 Felder in ${(System.nanoTime() - t) / 1_000_000} ms, Summe ${aus[0].sum()}"
        }
    }

    private fun pgn(): String {
        val baum = Zugbaum("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")
        baum.setzeTag("White", "Test \"A\"")
        checkNotNull(baum.ziehSan("e4"))
        baum.setzeKommentar(baum.aktuell.id, "Hauptzug")
        baum.zurueck()
        checkNotNull(baum.ziehSan("e3"))
        val text = Pgn.export(baum)
        val partie = Pgn.import(text).single()
        check(partie.fehler.isEmpty()) { partie.fehler.toString() }
        check("[FEN " in text && Pgn.export(checkNotNull(partie.baum)) == text) { "Rundlauf weicht ab: $text" }
        return text.substringAfter("\n\n").trim()
    }

    private fun textquelle(): String = DeutscheTexte.text(
        Aussage("matt.eingeleitet", mapOf("n" to Argument.Zahl(2)))
    ).also { check("2 Züge" in it) { it } }
}
