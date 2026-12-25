package de.schachcoach.core.engine

import java.io.File

/** Ein laufender UCI-Prozess. [liesZeile] blockiert und liefert null am Ende des Stroms. */
interface UciProzess {
    fun sende(zeile: String)
    fun liesZeile(): String?
    val lebt: Boolean
    fun zerstoere()
}

fun interface ProzessStarter {
    fun starte(): UciProzess
}

/** Startet eine Engine-Datei; Android übergibt `nativeLibraryDir/libstockfish.so`. */
class BinaerStarter(private val pfad: String) : ProzessStarter {
    override fun starte(): UciProzess {
        val p = ProcessBuilder(File(pfad).absolutePath).redirectErrorStream(true).start()
        val ein = p.inputStream.bufferedReader()
        val aus = p.outputStream.bufferedWriter()
        return object : UciProzess {
            override fun sende(zeile: String) {
                aus.write(zeile); aus.write("\n"); aus.flush()
            }
            override fun liesZeile(): String? = ein.readLine()
            override val lebt: Boolean get() = p.isAlive
            override fun zerstoere() { p.destroyForcibly() }
        }
    }
}
