package servicios

import repositorios.PedidoRepository

import modelo.EstadoPedido
import modelo.Pedido
import modelo.Usuario
import utils.formatearPesos

/** Registro de pedidos y consultas de jornada, conservando el reporte de consola de la etapa Kotlin. */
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

    /** Reporte textual conservado para la demostración académica de polimorfismo. */
    fun imprimirReporte() {
        println("\n========= REPORTE DE PEDIDOS DEL DÍA =========")
        if (pedidosDelDia.isEmpty()) { println("No se registraron pedidos."); return }
        for (pedido in pedidosDelDia.values) {
            val pizzas = pedido.cantidadesPorProducto.entries.joinToString(", ") { "${it.key.nombre} x${it.value}" }
            val etiqueta = if (pedido.estado == EstadoPedido.RECHAZADO) "Total referencial (venta no confirmada)" else "Total"
            println("Pedido #${pedido.id} | Cliente: ${pedido.cliente.nombre}")
            println("Pizzas: $pizzas")
            println("$etiqueta: ${formatearPesos(pedido.calcularTotal())} | Estado: ${pedido.estado}")
            println("Repartidor: ${pedido.repartidor?.nombre ?: "Sin asignar"}")
            // Llamada polimórfica desde referencias al tipo base Usuario.
            val roles: List<Usuario> = listOfNotNull(pedido.cliente, pedido.repartidor)
            println("Roles: ${roles.joinToString { "${it.describirRol()}: ${it.nombre}" }}")
            println("Productos: ${pedido.productos.joinToString { it.nombre }}")
            println("-----------------------------------------------")
        }
        println("Completados (Entregado): ${completados().size}")
        println("Pendientes (En preparación, Listo, En camino): ${pendientes().size}")
        println("Rechazados: ${rechazados().size}")
    }
}
