package persistencia

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import servicios.CatalogoDonna
import servicios.CatalogoPizzas
import servicios.InventarioService
import servicios.SesionPizzeria
import utils.Constantes

/** Sesión reconstruida y revisión esperada para la próxima escritura; null indica una jornada nueva. */
data class JornadaRecuperada(val sesion: SesionPizzeria, val revision: Long?)

/** Traduce el dominio real a una revisión atómica de Room. No depende de la UI. */
class JornadaRoom(private val almacen: AlmacenSesionRoom, private val ampliarCatalogo: Boolean = false) {
    suspend fun cargar(): JornadaRecuperada = withContext(Dispatchers.IO) {
        val fila = almacen.cargar()
        if (fila == null) {
            val sesion = if (ampliarCatalogo) SesionPizzeria(productos =
                InventarioService(Constantes.STOCK_INICIAL_INGREDIENTE, CatalogoDonna.menu)) else SesionPizzeria()
            JornadaRecuperada(sesion, null)
        } else {
            val restaurada = CodificadorJornada.restaurar(fila.versionFormato, fila.contenido)
            if (ampliarCatalogo && restaurada.productos.menu == CatalogoPizzas.menu) {
                val ampliada = CodificadorJornada.restaurar(fila.versionFormato, fila.contenido, ampliarCatalogo = true)
                // CAS: si otro escritor avanzó, se aborta sin sobrescribir su revisión.
                val revision = guardar(ampliada, fila.revision)
                JornadaRecuperada(ampliada, revision)
            } else {
                if (ampliarCatalogo) require(restaurada.productos.menu == CatalogoDonna.menu) {
                    "Catálogo persistido no reconocido; no se reinició la jornada"
                }
                JornadaRecuperada(restaurada, fila.revision)
            }
        }
    }

    /** El llamador conserva su revisión anterior si falla; nunca reinicia la base. */
    suspend fun guardar(sesion: SesionPizzeria, esperada: Long?): Long = withContext(Dispatchers.IO) {
        val contenido = sesion.exportarJornada()
        check(almacen.guardar(esperada, CodificadorJornada.VERSION, contenido)) {
            "La jornada cambió; no se sobrescribió la revisión persistida"
        }
        (esperada ?: 0L) + 1L
    }
}
