package persistencia

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import modelo.EstadoPedido
import modelo.Pedido
import servicios.ConfirmacionPedido
import servicios.ResultadoAvance
import servicios.SesionPizzeria
import servicios.SolicitudPedido

/** Resultado de una transición y pedido resultante; se usa para avisar solo después de guardar. */
data class AvancePersistido(val resultado: ResultadoAvance, val pedido: Pedido?)

/** Una operación de dominio se aplica a una copia privada, se guarda y solo entonces se publica. */
class JornadaOperativa private constructor(private val room: JornadaRoom, recuperada: JornadaRecuperada,
    private val alGuardar: () -> Unit, private val alAvanzar: (AvancePersistido) -> Unit) {
    val sesion: SesionPizzeria = recuperada.sesion.also { it.protegerMutaciones() }
    private var revision = recuperada.revision
    private val mutex = Mutex()

    companion object {
        suspend fun abrir(room: JornadaRoom, alGuardar: () -> Unit = {},
            alAvanzar: (AvancePersistido) -> Unit = {}): JornadaOperativa =
            JornadaOperativa(room, room.cargar(), alGuardar, alAvanzar)
    }

    private suspend fun <T> operar(trasGuardar: (T) -> Unit = {}, accion: (SesionPizzeria) -> Pair<T, Boolean>): T =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val candidata = CodificadorJornada.restaurar(CodificadorJornada.VERSION, sesion.exportarJornada())
                val (resultado, guardar) = accion(candidata)
                if (guardar) {
                    // Una cancelación de la Activity no puede dejar SQLite y la memoria divergentes.
                    withContext(NonCancellable) {
                        revision = room.guardar(candidata, revision)
                        sesion.adoptarConfirmada(candidata)
                        // El aviso es un efecto posterior al commit, nunca una condición de la venta.
                        alGuardar()
                        trasGuardar(resultado)
                    }
                }
                resultado
            }
        }

    suspend fun confirmar(solicitud: SolicitudPedido): ConfirmacionPedido = operar { candidata ->
        // Usar los precios y recetas del catálogo autorizado, no los valores de una vista externa.
        val cantidades = solicitud.cantidades.mapKeys { (producto, _) ->
            requireNotNull(candidata.productos.menu.find { it == producto }) { "Producto no registrado" }
        }
        val resultado = candidata.confirmarPedido(solicitud.copy(cantidades = cantidades))
        resultado to true
    }

    /** Verifica el estado esperado dentro del mismo Mutex que protege la escritura. */
    suspend fun avanzarSiEstado(id: Int, esperado: EstadoPedido): AvancePersistido? = operar(trasGuardar = { it?.let(alAvanzar) }) { candidata ->
        val pedido = candidata.buscarPedido(id)
        if (pedido == null || pedido.estado != esperado) {
            null to false
        } else {
            val resultado = candidata.avanzarEstado(id)
            AvancePersistido(resultado, candidata.buscarPedido(id)) to (resultado == ResultadoAvance.ACTUALIZADO)
        }
    }

    suspend fun avanzar(id: Int): AvancePersistido = operar(trasGuardar = alAvanzar) { candidata ->
        val resultado = candidata.avanzarEstado(id)
        AvancePersistido(resultado, candidata.buscarPedido(id)) to (resultado == ResultadoAvance.ACTUALIZADO)
    }
}
