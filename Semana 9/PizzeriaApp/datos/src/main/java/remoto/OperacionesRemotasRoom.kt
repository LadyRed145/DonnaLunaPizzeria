package remoto

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** Bitácora local privada de mutaciones. No contiene JWT, contraseña ni clave secreta. */
@Entity(tableName = "operaciones_remotas", indices = [Index(value = ["usuarioId", "creadaEn"])])
data class OperacionRemotaLocal(
    @PrimaryKey val clave: String,
    val usuarioId: String,
    val tipo: String,
    val datosJson: String,
    val creadaEn: Long,
    val resultadoJson: String? = null
) {
    override fun toString(): String = "OperacionRemotaLocal(clave=$clave, tipo=$tipo, completada=${resultadoJson != null})"
}

@Dao
interface OperacionRemotaDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertar(operacion: OperacionRemotaLocal): Long

    @Query("SELECT * FROM operaciones_remotas WHERE clave = :clave LIMIT 1")
    suspend fun buscar(clave: String): OperacionRemotaLocal?

    @Query("SELECT * FROM operaciones_remotas WHERE usuarioId = :usuario AND resultadoJson IS NULL ORDER BY creadaEn")
    suspend fun pendientes(usuario: String): List<OperacionRemotaLocal>

    @Query("DELETE FROM operaciones_remotas WHERE clave = :clave AND usuarioId = :usuario AND resultadoJson IS NULL")
    suspend fun eliminarRechazada(clave: String, usuario: String): Int

    @Query("UPDATE operaciones_remotas SET resultadoJson = :resultado WHERE clave = :clave AND usuarioId = :usuario AND resultadoJson IS NULL")
    suspend fun completar(clave: String, usuario: String, resultado: String): Int
}

@Database(entities = [OperacionRemotaLocal::class], version = 1, exportSchema = true)
abstract class OperacionesRemotasRoom : RoomDatabase() {
    abstract fun operaciones(): OperacionRemotaDao

    companion object {
        const val NOMBRE = "donna_operaciones_remotas.db"

        /** Base nueva e independiente; nunca migra ni reinicia la jornada original. */
        fun abrir(contexto: Context, nombre: String = NOMBRE): OperacionesRemotasRoom =
            Room.databaseBuilder(contexto.applicationContext, OperacionesRemotasRoom::class.java, nombre).build()
    }
}
