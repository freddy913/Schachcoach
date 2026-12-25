package de.schachcoach.bild

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException
import java.util.UUID

/** Längste Kante der gespeicherten Bilder; die Erkennung rechnet ohnehin nicht größer. */
const val MAX_KANTE = 1600
private const val MAX_BYTES = 60L * 1024 * 1024

data class Bilddatei(val name: String, val breite: Int, val hoehe: Int)

/** Bilder im privaten Cache: gedreht nach EXIF, verkleinert, als JPEG. */
object Bildspeicher {
    fun wurzel(context: Context) = File(context.cacheDir, "bilder")
    fun ordner(context: Context, sitzung: String) = File(wurzel(context), sitzung).apply { mkdirs() }
    fun aufnahmeOrdner(context: Context) = ordner(context, "aufnahme")

    /** Blockierend. Null, wenn das Bild nicht lesbar ist. */
    fun importiere(context: Context, quelle: Uri, ziel: File): Bilddatei? {
        val roh = File(ziel, "roh-" + UUID.randomUUID())
        try {
            ziel.mkdirs()
            val strom = context.contentResolver.openInputStream(quelle) ?: return null
            strom.use { ein ->
                roh.outputStream().use { aus ->
                    val puffer = ByteArray(64 * 1024)
                    var summe = 0L
                    while (true) {
                        val n = ein.read(puffer)
                        if (n < 0) break
                        summe += n
                        if (summe > MAX_BYTES) return null
                        aus.write(puffer, 0, n)
                    }
                }
            }
            val bild = lade(roh, MAX_KANTE, drehung(roh)) ?: return null
            val name = UUID.randomUUID().toString() + ".jpg"
            File(ziel, name).outputStream().use { bild.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            val ergebnis = Bilddatei(name, bild.width, bild.height)
            bild.recycle()
            return ergebnis
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            // Fremde Anbieter werfen auch SecurityException, IllegalStateException und andere.
            return null
        } catch (_: OutOfMemoryError) {
            return null
        } finally {
            roh.delete()
        }
    }

    /** EXIF-Ausrichtung als Matrix; die Einheitsmatrix, wenn keine Angabe da ist. */
    fun drehung(datei: File): Matrix {
        val m = Matrix()
        val wert = try {
            ExifInterface(datei.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        } catch (_: IOException) {
            1
        }
        when (wert) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        }
        return m
    }

    /** Lädt höchstens [kante] Pixel groß und wendet [matrix] an. */
    fun lade(datei: File, kante: Int, matrix: Matrix = Matrix()): Bitmap? {
        val grenzen = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(datei.absolutePath, grenzen)
        val lang = maxOf(grenzen.outWidth, grenzen.outHeight)
        if (lang <= 0) return null
        var teiler = 1
        while (lang / (teiler * 2) >= kante) teiler *= 2
        val optionen = BitmapFactory.Options().apply {
            inSampleSize = teiler
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bild = BitmapFactory.decodeFile(datei.absolutePath, optionen) ?: return null
        val faktor = minOf(1f, kante.toFloat() / maxOf(bild.width, bild.height))
        // Sehr schmale Bilder dürfen beim Verkleinern nicht auf 0 Pixel fallen.
        val m = Matrix(matrix).apply { preScale(maxOf(faktor, 1f / bild.width), maxOf(faktor, 1f / bild.height)) }
        if (m.isIdentity) return bild
        val fertig = Bitmap.createBitmap(bild, 0, 0, bild.width, bild.height, m, true)
        if (fertig !== bild) bild.recycle()
        return fertig
    }

    /** Entfernt alle Dateien der Sitzung außer [behalten]. */
    fun raeumeAuf(ordner: File, behalten: Set<String>) {
        ordner.listFiles()?.forEach { if (it.name !in behalten) it.delete() }
    }
}
