package de.schachcoach

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.schachcoach.daten.Datenbank
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

fun testContainer(engine: FakeEngine = FakeEngine()): AppContainer {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, Datenbank::class.java).allowMainThreadQueries().build()
    return AppContainer(context, engine, db)
}

/** Arbeitet den Main-Looper ab, bis die Bedingung gilt (Hintergrund-Threads laufen echt). */
fun warte(was: String = "Bedingung", bedingung: () -> Boolean) {
    val ende = System.currentTimeMillis() + 15_000
    while (true) {
        shadowOf(Looper.getMainLooper()).idle()
        if (bedingung()) return
        check(System.currentTimeMillis() < ende) { "Zeit abgelaufen: $was" }
        Thread.sleep(10)
    }
}

fun <T> block(f: suspend () -> T): T = runBlocking { f() }
