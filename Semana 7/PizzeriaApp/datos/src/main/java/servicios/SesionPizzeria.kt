package servicios

import java.time.LocalDate
import modelo.Cliente
import modelo.EstadoPedido
import modelo.Pedido
import modelo.Producto
import repositorios.ClienteRepository
import repositorios.PedidoRepository
import repositorios.ProductoRepository
import utils.Constantes
import utils.formatearTelefono
import utils.revisarDatosCliente

/** Datos de entrada independientes del formulario y de Compose. */
data class SolicitudPedido(
    val nombre: String,
    val direccion: String,
    val telefono: String,
    val correo: String,
    val cantidades: Map<Producto, Int>,
    val notas: String,
    val zona: String,
    val fechaPromocion: LocalDate? = null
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
    val clientes: ClienteRepository = RegistroClientesService(),
    val productos: ProductoRepository = InventarioService(Constantes.STOCK_INICIAL_INGREDIENTE),
    val pedidos: PedidoRepository = JornadaService(),
    private val repartidores: RepartidorService = RepartidorService()
) {
    private val bloqueo = Any()

    fun consultarResumen(): ResumenJornada = synchronized(bloqueo) {
        ResumenJornada(clientes.cantidadRegistrada(), pedidos.cantidadRegistrada(),
            clientes.ultimoClienteRegistrado()?.nombre)
    }

    fun confirmarPedido(solicitud: SolicitudPedido): ConfirmacionPedido = synchronized(bloqueo) {
        val error = revisarDatosCliente(solicitud.nombre, solicitud.direccion,
            solicitud.telefono, solicitud.correo).primerError()
        if (error != null) throw IllegalArgumentException(error)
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
            promocion = solicitud.fechaPromocion?.let(PromocionesService::obtenerPromocion)
        )
        val evaluacion = productos.confirmarPedido(pedido.cantidadesPorProducto)
        if (evaluacion.confirmado) {
            repartidores.asignarMasCercano(solicitud.zona)?.let(pedido::asignarRepartidor)
        } else {
            pedido.cambiarEstado(EstadoPedido.RECHAZADO)
        }
        clientes.registrar(cliente)
        pedidos.registrar(pedido, if (evaluacion.confirmado) solicitud.zona else null)
        ConfirmacionPedido(pedido, evaluacion.faltantes)
    }

    fun avanzarEstado(id: Int): ResultadoAvance = synchronized(bloqueo) {
        val pedido = requireNotNull(pedidos.buscar(id)) { "Pedido #$id no encontrado." }
        when (pedido.estado) {
            EstadoPedido.EN_PREPARACION -> pedido.cambiarEstado(EstadoPedido.LISTO)
            EstadoPedido.LISTO -> {
                if (pedido.repartidor == null) {
                    val zona = pedidos.zonaDePedido(id) ?: "Centro"
                    repartidores.asignarMasCercano(zona)?.let(pedido::asignarRepartidor)
                }
                val asignado = pedido.repartidor ?: return@synchronized ResultadoAvance.SIN_REPARTIDOR
                asignado.entregarPedido(pedido)
            }
            EstadoPedido.EN_CAMINO -> pedido.cambiarEstado(EstadoPedido.ENTREGADO)
            EstadoPedido.ENTREGADO, EstadoPedido.RECHAZADO -> return@synchronized ResultadoAvance.TERMINAL
        }
        ResultadoAvance.ACTUALIZADO
    }
}
