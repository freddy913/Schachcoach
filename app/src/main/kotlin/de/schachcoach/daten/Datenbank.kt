package de.schachcoach.daten

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Eine Partie oder Stellung samt Varianten (als PGN). [gespeichert] = false ist ein Entwurf:
 * der automatisch gesicherte laufende Stand, der nicht in der Liste erscheint.
 * [pfad] beschreibt den aktuellen Knoten als Folge von Kind-Indizes ("0.0.1").
 * Die Kennzahlen füllt die Partieauswertung.
 */
@Entity(tableName = "partie")
data class Partie(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titel: String = "",
    val pgn: String,
    val pfad: String = "",
    val erstellt: Long,
    val geaendert: Long,
    val gespeichert: Boolean = false,
    /** "WEISS", "SCHWARZ", "BEIDE" oder null (noch nicht gefragt). */
    val nutzerfarbe: String? = null,
    /** "WHITE", "BLACK" oder null (Nutzer spielt beide Seiten). */
    val engineSeite: String? = null,
    val gedreht: Boolean = false,
    val genauigkeit: Double? = null,
    val bewerteteZuege: Int? = null,
    val patzer: Int? = null,
    val fehler: Int? = null,
    val ungenauigkeiten: Int? = null,
    val ausgewertet: Long? = null,
)

@Dao
interface PartieDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun fuegeEin(partie: Partie): Long

    @Query("SELECT * FROM partie WHERE id = :id")
    suspend fun lade(id: Long): Partie?

    @Query("UPDATE partie SET pgn = :pgn, pfad = :pfad, engineSeite = :engineSeite, gedreht = :gedreht, geaendert = :zeit WHERE id = :id")
    suspend fun sichere(id: Long, pgn: String, pfad: String, engineSeite: String?, gedreht: Boolean, zeit: Long)

    @Query("UPDATE partie SET titel = :titel, gespeichert = 1, geaendert = :zeit WHERE id = :id")
    suspend fun speichere(id: Long, titel: String, zeit: Long)

    @Query("UPDATE partie SET titel = :titel WHERE id = :id")
    suspend fun benenne(id: Long, titel: String)

    @Query(
        "UPDATE partie SET nutzerfarbe = :farbe, genauigkeit = :genauigkeit, bewerteteZuege = :zuege, " +
            "patzer = :patzer, fehler = :fehler, ungenauigkeiten = :ungenau, ausgewertet = :zeit WHERE id = :id"
    )
    suspend fun setzeAuswertung(id: Long, farbe: String, genauigkeit: Double?, zuege: Int?, patzer: Int?, fehler: Int?, ungenau: Int?, zeit: Long)

    @Query(
        "SELECT * FROM partie WHERE gespeichert = 1 AND (titel LIKE '%' || :suche || '%' ESCAPE '\\' " +
            "OR pgn LIKE '%' || :suche || '%' ESCAPE '\\') ORDER BY geaendert DESC"
    )
    fun gespeicherte(suche: String): Flow<List<Partie>>

    @Query("SELECT * FROM partie WHERE ausgewertet IS NOT NULL AND id != :ausser ORDER BY ausgewertet")
    suspend fun ausgewertete(ausser: Long): List<Partie>

    @Query("SELECT * FROM partie WHERE gespeichert = 0 ORDER BY geaendert DESC LIMIT 1")
    suspend fun letzterEntwurf(): Partie?

    @Query("DELETE FROM partie WHERE id = :id")
    suspend fun loesche(id: Long)

    /** Behält die neuesten [behalten] Entwürfe. */
    @Query("DELETE FROM partie WHERE gespeichert = 0 AND id NOT IN (SELECT id FROM partie WHERE gespeichert = 0 ORDER BY geaendert DESC, id DESC LIMIT :behalten)")
    suspend fun raeumeEntwuerfeAuf(behalten: Int)
}

@Database(entities = [Partie::class], version = 1, exportSchema = true)
abstract class Datenbank : RoomDatabase() {
    abstract fun partien(): PartieDao
}
