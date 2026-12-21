package persistencia

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [SesionPersistida::class], version = 1, exportSchema = true)
abstract class DonnaBaseDatos : RoomDatabase() {
    abstract fun sesionDao(): SesionDao

    companion object {
        const val NOMBRE = "donna_luna.db"

        /** Sin consultas en el hilo principal ni migraciones destructivas. */
        fun abrir(context: Context, nombre: String = NOMBRE): DonnaBaseDatos =
            Room.databaseBuilder(context.applicationContext, DonnaBaseDatos::class.java, nombre)
                .build()
    }
}
