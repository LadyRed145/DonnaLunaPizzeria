package persistencia

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Una revisión completa de la jornada, guardada como una unidad indivisible. */
@Entity(tableName = "sesion_persistida")
data class SesionPersistida(
    @PrimaryKey val id: Int = 1,
    val revision: Long,
    val versionFormato: Int,
    val contenido: String
)
