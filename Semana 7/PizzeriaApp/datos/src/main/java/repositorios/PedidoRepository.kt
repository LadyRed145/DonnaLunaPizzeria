package repositorios

import modelo.Pedido

/** Registro y consultas de pedidos de una jornada. */
interface PedidoRepository {
    fun registrar(pedido: Pedido, zona: String? = null)
    fun buscar(id: Int): Pedido?
    fun zonaDePedido(id: Int): String?
    fun cantidadRegistrada(): Int
    fun pendientes(): List<Pedido>
    fun completados(): List<Pedido>
    fun rechazados(): List<Pedido>
}
