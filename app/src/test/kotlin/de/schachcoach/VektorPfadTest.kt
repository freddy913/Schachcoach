package de.schachcoach

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Androids nativer VectorDrawable-Parser wertet relative Teilpfade nach z anders aus als SVG;
 * Robolectric zeigt das nicht, deshalb wird der Quelltext geprüft.
 */
class VektorPfadTest {
    private val ordner = File("src/main/res").listFiles()!!.filter { it.name.startsWith("drawable") || it.name.startsWith("mipmap") }
    private val pfade = ordner.flatMap { it.listFiles()!!.toList() }.filter { it.extension == "xml" }.flatMap { datei ->
        Regex("""pathData="([^"]*)"""").findAll(datei.readText()).map { datei.name to it.groupValues[1] }.toList()
    }

    @Test
    fun keinRelativerTeilpfadNachZ() {
        assertTrue(pfade.size > 30)
        assertEquals(emptyList(), pfade.filter { Regex("""[zZ][\s,]*m""").containsMatchIn(it.second) })
    }

    @Test
    fun figurenSindReinAbsolut() {
        val figuren = pfade.filter { it.first.startsWith("figur_") }
        assertEquals(12, figuren.map { it.first }.distinct().size)
        assertEquals(emptyList(), figuren.filter { p -> p.second.any { it.isLowerCase() } })
    }
}
