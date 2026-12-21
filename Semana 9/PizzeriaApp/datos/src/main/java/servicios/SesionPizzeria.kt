package servicios

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import modelo.Cliente
import modelo.EstadoPedido
import modelo.Pedido
import modelo.Producto
import persistencia.CodificadorJornada
import repositorios.ClienteRepository
import repositorios.PedidoRepository
import repositorios.ProductoRepository
import utils.Constantes
import utils.ReglasEntrega
import utils.formatearTelefono
import utils.revisarDatosCliente
import utils.revisarEntrega
import java.time.LocalDate
import java.util.UUID

/** Datos de entrada independientes del formulario y de Compose. */
data class SolicitudPedido(
    val nombre: String,
    val direccion: String,
    val telefono: String,
    val correo: String,
    val cantidades: Map<Producto, Int>,
    val notas: String,
    val zona: String,
    val fechaPromocion: LocalDate? = null,
    // Una clave por intención de compra; null conserva el contrato de las llamadas antiguas.
    val identificadorConfirmacion: UUID? = null
)

/** Resultado de la confirmación: pedido registrado y faltantes detectados. */
data class ConfirmacionPedido(val pedido: Pedido, val faltantes: Map<String, Long>)

/** Instantánea de los indicadores básicos de una sesión. */
data class ResumenJornada(val totalClientes: Int, val totalPedidos: Int, val ultimoCliente: String?)

/** Resultado de intentar avanzar el estado de un pedido. */
enum class ResultadoAvance { ACTUALIZADO, SIN_REPARTIDOR, TERMINAL }

/**
 * Coordina operaciones de una única sesión en memoria. Los repositorios conservan
 * sus datos originales; las reglas de cálculo y transición permanecen en las entidades.
 * El bloqueo permite consultar el resumen desde un dispatcher distinto sin observar
 * un registro de pedido a medio completar.
 */
class SesionPizzeria(
    clientes: ClienteRepository = RegistroClientesService(),
    productos: ProductoRepository = InventarioService(Constantes.STOCK_INICIAL_INGREDIENTE),
    pedidos: PedidoRepository = JornadaService(),
    repartidores: RepartidorService = RepartidorService()
) {
    private val bloqueo = Any()
    private data class Datos(val clientes: ClienteRepository, val productos: ProductoRepository,
                             val pedidos: PedidoRepository, val repartidores: RepartidorService)
    @Volatile private var datos = Datos(clientes, productos, pedidos, repartidores)
    val clientes: ClienteRepository get() = datos.clientes
    val productos: ProductoRepository get() = datos.productos
    val pedidos: PedidoRepository get() = datos.pedidos
    private val repartidores: RepartidorService get() = datos.repartidores
    private var gestionPersistente = false

    /** La sesión publicada solo cambia después de confirmar la transacción. */
    internal fun protegerMutaciones() = synchronized(bloqueo) { gestionPersistente = true }

    internal fun adoptarConfirmada(candidata: SesionPizzeria) = synchronized(bloqueo) {
        datos = candidata.datos
        _estado.value = candidata.estado.value
    }

    /** Consulta conjunta en el orden de los grupos; el llamador mantiene el bloqueo de sesión. */
    private fun todosLosPedidos(): List<Pedido> =
        pedidos.pendientes() + pedidos.completados() + pedidos.rechazados()

    fun ultimoPedido(): Pedido? = synchronized(bloqueo) {
        todosLosPedidos().maxByOrNull { it.id }
    }

    fun buscarPedido(id: Int): Pedido? = synchronized(bloqueo) { pedidos.buscar(id) }

    private val _estado = MutableStateFlow(capturarEstado())
    val estado: StateFlow<EstadoSesion> = _estado.asStateFlow()

    private fun capturarEstado(): EstadoSesion {
        val filas = todosLosPedidos().map {
            PedidoSesion(it.id, it.cliente.nombre, it.estado, pedidos.zonaDePedido(it.id),
                it.repartidor?.nombre, it.calcularTotal(), it.identificadorPersistente)
        }
        return EstadoSesion(consultarResumen(), java.util.Collections.unmodifiableList(filas),
            productos.stockInicial, java.util.Collections.unmodifiableMap(productos.consultarExistencias().toMap()),
            java.util.Collections.unmodifiableList(repartidores.disponibles.map {
                RepartidorSesion(it.nombre, it.zona, it.disponible)
            }))
    }

    /** Publicar solamente después de completar la operación de negocio. */
    private fun publicarEstado() { _estado.value = capturarEstado() }

    /** Datos completos, solo para el almacenamiento privado. No usar para compartir externamente. */
    internal fun exportarJornada(): String = synchronized(bloqueo) {
        val registro = clientes as? RegistroClientesService
            ?: error("El registro no admite exportación completa")
        CodificadorJornada.codificar(registro.registros(),
            todosLosPedidos().sortedBy { it.id },
            pedidos, productos, repartidores.disponibles)
    }

    fun consultarResumen(): ResumenJornada = synchronized(bloqueo) {
        ResumenJornada(clientes.cantidadRegistrada(), pedidos.cantidadRegistrada(),
            clientes.ultimoClienteRegistrado()?.nombre)
    }

    fun confirmarPedido(solicitud: SolicitudPedido): ConfirmacionPedido = synchronized(bloqueo) {
        check(!gestionPersistente) { "Usa la operación persistente para confirmar pedidos" }
        // El UUID del intento se almacena como el UUID del pedido: también protege tras reabrir Room.
        solicitud.identificadorConfirmacion?.let { clave ->
            val existente = todosLosPedidos()
                .firstOrNull { it.identificadorPersistente == clave }
            require(existente == null) {
                "La confirmación ya fue registrada como pedido #${existente?.id}. Revisa la jornada antes de repetirla."
            }
        }
        val error = revisarDatosCliente(solicitud.nombre, solicitud.direccion,
            solicitud.telefono, solicitud.correo).primerError()
        if (error != null) throw IllegalArgumentException(error)
        revisarEntrega(solicitud.zona, solicitud.notas).primerError()?.let {
            throw IllegalArgumentException(it)
        }
        val telefono = solicitud.telefono.trim()
        val cliente = Cliente(
            solicitud.nombre.trim(), solicitud.direccion.trim(),
            if (telefono.isBlank()) "No informado" else formatearTelefono(telefono),
            solicitud.correo.trim().takeIf { it.isNotEmpty() }
        )
        val pedido = Pedido(
            id = Constantes.ID_INICIAL_PEDIDOS + pedidos.cantidadRegistrada(),
            cliente = cliente, cantidades = solicitud.cantidades,
            notas = solicitud.notas.trim().takeIf { it.isNotEmpty() },
            promocion = solicitud.fechaPromocion?.let(PromocionesService::obtenerPromocion),
            identificadorPersistente = solicitud.identificadorConfirmacion ?: UUID.randomUUID()
        )
        val evaluacion = productos.confirmarPedido(pedido.cantidadesPorProducto)
        if (evaluacion.confirmado) {
            repartidores.asignarMasCercano(solicitud.zona)?.let(pedido::asignarRepartidor)
        } else {
            pedido.cambiarEstado(EstadoPedido.RECHAZADO)
        }
        clientes.registrar(cliente)
        pedidos.registrar(pedido, if (evaluacion.confirmado) solicitud.zona else null)
        publicarEstado()
        ConfirmacionPedido(pedido, evaluacion.faltantes)
    }

    fun avanzarEstado(id: Int): ResultadoAvance = synchronized(bloqueo) {
        check(!gestionPersistente) { "Usa la operación persistente para avanzar pedidos" }
        val pedido = requireNotNull(pedidos.buscar(id)) { "Pedido #$id no encontrado." }
        when (pedido.estado) {
            EstadoPedido.EN_PREPARACION -> pedido.cambiarEstado(EstadoPedido.LISTO)
            EstadoPedido.LISTO -> {
                if (pedido.repartidor == null) {
                    // Compatibilidad con zonas históricas anteriores a la validación estricta.
                    val registrada = pedidos.zonaDePedido(id)
                    val zona = ReglasEntrega.zonas.firstOrNull { it.equals(registrada, ignoreCase = true) } ?: "Centro"
                    repartidores.asignarMasCercano(zona)?.let(pedido::asignarRepartidor)
                }
                val asignado = pedido.repartidor ?: return@synchronized ResultadoAvance.SIN_REPARTIDOR
                asignado.entregarPedido(pedido)
            }
            EstadoPedido.EN_CAMINO -> pedido.cambiarEstado(EstadoPedido.ENTREGADO)
            EstadoPedido.ENTREGADO, EstadoPedido.RECHAZADO -> return@synchronized ResultadoAvance.TERMINAL
        }
        publicarEstado()
        ResultadoAvance.ACTUALIZADO
    }
}
