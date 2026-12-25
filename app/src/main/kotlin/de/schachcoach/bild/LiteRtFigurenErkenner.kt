package de.schachcoach.bild

import android.content.Context
import de.schachcoach.vision.FigurenErkenner
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Figurenerkennung mit einem LiteRT-Modell aus den Assets: Eingabe [N,[hoehe],64,3] float32 0..1 RGB,
 * Ausgabe [N,13] in der Reihenfolge leer, P,N,B,R,Q,K, p,n,b,r,q,k. Nicht threadsicher.
 */
class LiteRtFigurenErkenner(context: Context, modell: String, private val hoehe: Int = 64) : FigurenErkenner, AutoCloseable {
    private val interpreter: Interpreter
    private var anzahl = 0

    init {
        val puffer = context.assets.openFd(modell).use { fd ->
            FileInputStream(fd.fileDescriptor).use {
                it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }
        interpreter = Interpreter(puffer, Interpreter.Options().setNumThreads(2))
    }

    override fun klassifiziere(felder: List<Mat>): Array<FloatArray> {
        val ausgabe = Array(felder.size) { FloatArray(13) }
        val eingabe = eingabe(felder)
        interpreter.run(eingabe, ausgabe)
        return ausgabe
    }

    /** Für Modelle mit zweitem Ausgang: (Wahrscheinlichkeiten [N,13], Merkmale [N,n]). */
    fun mitMerkmalen(felder: List<Mat>): Pair<Array<FloatArray>, Array<FloatArray>> {
        val eingabe = eingabe(felder)
        val klassen = if (interpreter.getOutputTensor(0).shape().last() == 13) 0 else 1
        val laenge = interpreter.getOutputTensor(1 - klassen).shape().last()
        val softmax = Array(felder.size) { FloatArray(13) }
        val merkmale = Array(felder.size) { FloatArray(laenge) }
        interpreter.runForMultipleInputsOutputs(arrayOf<Any>(eingabe), mapOf<Int, Any>(klassen to softmax, 1 - klassen to merkmale))
        return softmax to merkmale
    }

    private fun eingabe(felder: List<Mat>): ByteBuffer {
        if (felder.size != anzahl) {
            interpreter.resizeInput(0, intArrayOf(felder.size, hoehe, BREITE, 3))
            interpreter.allocateTensors()
            anzahl = felder.size
        }
        val eingabe = ByteBuffer.allocateDirect(felder.size * hoehe * BREITE * 3 * 4).order(ByteOrder.nativeOrder())
        val bytes = ByteArray(hoehe * BREITE * 3)
        for (feld in felder) {
            require(feld.rows() == hoehe && feld.cols() == BREITE && feld.type() == CvType.CV_8UC3) { "Falsche Kachelgröße" }
            feld.get(0, 0, bytes)
            for (b in bytes) eingabe.putFloat((b.toInt() and 0xFF) / 255f)
        }
        eingabe.rewind()
        return eingabe
    }

    override fun close() = interpreter.close()

    private companion object {
        const val BREITE = 64
    }
}
