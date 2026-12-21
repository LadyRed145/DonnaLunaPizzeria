package servicios

import modelo.EstadoPedido
import modelo.Pedido
import repositorios.PedidoRepository

/** Registro de pedidos y consultas de jornada mediante el contrato del repositorio. */
class JornadaService : PedidoRepository {
    // Índice por ID: evita copiar todo el arreglo al registrar y recorrerlo al buscar.
    private val pedidosDelDia = linkedMapOf<Int, Pedido>()
    private val zonas = linkedMapOf<Int, String>()

    override fun registrar(pedido: Pedido, zona: String?) {
        require(!pedidosDelDia.containsKey(pedido.id)) { "ID duplicado #${pedido.id}" }
        pedidosDelDia[pedido.id] = pedido
        if (zona != null) zonas[pedido.id] = zona
    }

    override fun buscar(id: Int): Pedido? = pedidosDelDia[id]
    override fun zonaDePedido(id: Int): String? = zonas[id]
    override fun cantidadRegistrada(): Int = pedidosDelDia.size
    override fun pendientes(): List<Pedido> = pedidosDelDia.values.filter {
        when (it.estado) {
            EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO, EstadoPedido.EN_CAMINO -> true
            else -> false
        }
    }
    override fun completados(): List<Pedido> = pedidosDelDia.values.filter { it.estado == EstadoPedido.ENTREGADO }
    override fun rechazados(): List<Pedido> = pedidosDelDia.values.filter { it.estado == EstadoPedido.RECHAZADO }
}
