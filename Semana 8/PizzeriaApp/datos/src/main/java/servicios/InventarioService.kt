package servicios

import modelo.Producto
import repositorios.ProductoRepository
import repositorios.ResultadoInventario

/**
 * Inventario de ingredientes en memoria. La persistencia de la jornada completa corresponde a Room.
 * Se inicia con [stockInicial] porciones de cada ingrediente del catálogo.
 */
class InventarioService(
    override val stockInicial: Int,
    catalogo: List<Producto> = CatalogoPizzas.menu
) : ProductoRepository {
    override val menu: List<Producto> = catalogo.toList()
    init {
        require(stockInicial >= 0) { "El stock inicial no puede ser negativo" }
    }

    val stockInicialPorIngrediente: Map<String, Long>
    private val existencias: MutableMap<String, Long>

    init {
        val ingredientes = catalogo.flatMap { it.ingredientes.keys }.distinct()
        stockInicialPorIngrediente = ingredientes.associateWith { stockInicial.toLong() }
        existencias = stockInicialPorIngrediente.toMutableMap()
    }

    /** Snapshot: ningún consumidor externo puede alterar el stock interno. */
    override fun consultarExistencias(): Map<String, Long> = existencias.toMap()

    /** Restaura una instantánea validada antes de publicar la sesión. */
    internal fun restaurarExistencias(datos: Map<String, Long>) {
        require(datos.keys == existencias.keys && datos.values.all { it >= 0 }) {
            "Inventario persistido inválido"
        }
        existencias.putAll(datos)
    }

    fun calcularIngredientesNecesarios(cantidades: Map<Producto, Int>): Map<String, Long> =
        DisponibilidadInventario.requeridos(cantidades)

    /**
     * Comprueba TODO el lote antes de descontar una sola porción.
     * Un pedido con faltantes se rechaza sin modificar el inventario.
     */
    override fun confirmarPedido(cantidades: Map<Producto, Int>): ResultadoInventario {
        val requeridos = calcularIngredientesNecesarios(cantidades)
        val disponibles = consultarExistencias()
        val faltantes = DisponibilidadInventario.faltantes(requeridos, disponibles)

        if (faltantes.isNotEmpty()) {
            return ResultadoInventario(false, requeridos, faltantes, disponibles)
        }

        for ((ingrediente, necesarios) in requeridos) {
            existencias[ingrediente] = requireNotNull(existencias[ingrediente]) - necesarios
        }
        return ResultadoInventario(true, requeridos, emptyMap(), disponibles)
    }
}
