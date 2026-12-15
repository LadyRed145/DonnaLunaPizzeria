package persistencia

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SesionDao {
    @Query("SELECT * FROM sesion_persistida WHERE id = 1")
    suspend fun cargar(): SesionPersistida?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarInicial(estado: SesionPersistida): Long

    /** Compare-and-set atómico: un escritor atrasado nunca pisa una revisión nueva. */
    @Query("""
        UPDATE sesion_persistida
        SET revision = :nueva, versionFormato = :formato, contenido = :contenido
        WHERE id = 1 AND revision = :esperada
    """)
    suspend fun actualizar(
        esperada: Long, nueva: Long, formato: Int, contenido: String
    ): Int
}
