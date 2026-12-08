package repositorios

import modelo.Producto

/** Catálogo y existencias de productos de la sesión. */
interface ProductoRepository {
    val menu: List<Producto>
    val stockInicial: Int
    fun consultarExistencias(): Map<String, Long>
    fun confirmarPedido(cantidades: Map<Producto, Int>): ResultadoInventario
}
