package servicios

import modelo.Producto
import utils.Constantes
import utils.esCantidadTotalValida
import utils.esCantidadValida

/** Reglas puras: no reservan ni modifican existencias. */
object DisponibilidadInventario {
    /** Calcula ingredientes para todas las variedades y cantidades del pedido. */
    fun requeridos(cantidades: Map<Producto, Int>): Map<String, Long> {
        // La regla de total incluye la selección vacía; la comprobación individual conserva su mensaje específico.
        require(cantidades.values.all(::esCantidadValida)) { Constantes.MENSAJE_CANTIDAD_PRODUCTO }
        require(esCantidadTotalValida(cantidades.values)) { Constantes.MENSAJE_CANTIDAD_TOTAL }
        val requeridos = linkedMapOf<String, Long>()
        for ((producto, cantidadProducto) in cantidades) {
            require(producto.ingredientes.isNotEmpty()) {
                "El producto ${producto.nombre} no tiene una receta configurada"
            }
            for ((ingrediente, porcionesPorProducto) in producto.ingredientes) {
                require(porcionesPorProducto > 0) {
                    "Las porciones del ingrediente $ingrediente deben ser positivas"
                }
                val cantidadNecesaria = porcionesPorProducto.toLong() * cantidadProducto.toLong()
                requeridos[ingrediente] = (requeridos[ingrediente] ?: 0L) + cantidadNecesaria
            }
        }
        return requeridos
    }

    fun faltantes(requeridos: Map<String, Long>, existencias: Map<String, Long>): Map<String, Long> =
        requeridos.mapNotNull { (ingrediente, necesario) ->
            calcularFaltante(ingrediente, necesario, existencias)
        }.toMap()

    /** Evalúa una unidad extra sobre todos los ingredientes ya comprometidos por el borrador. */
    fun faltantesAlAgregar(producto: Producto, requeridos: Map<String, Long>,
                          existencias: Map<String, Long>): Map<String, Long> =
        producto.ingredientes.mapNotNull { (ingrediente, porciones) ->
            val necesario = (requeridos[ingrediente] ?: 0L) + porciones.toLong()
            calcularFaltante(ingrediente, necesario, existencias)
        }.toMap()

    /** Misma comparación para el carrito preventivo y la confirmación definitiva. */
    private fun calcularFaltante(
        ingrediente: String,
        necesario: Long,
        existencias: Map<String, Long>
    ): Pair<String, Long>? {
        val disponible = existencias[ingrediente] ?: 0L
        return if (disponible < necesario) ingrediente to (necesario - disponible) else null
    }
}
