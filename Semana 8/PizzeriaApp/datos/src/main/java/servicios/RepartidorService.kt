package servicios

import modelo.Repartidor
import utils.ReglasEntrega

/** Prioridad de zonas vecinas inventada para la simulación (NO distancias GPS). */
class RepartidorService(
    plantilla: List<Repartidor> = listOf(
        Repartidor("Carlos", zona = "Centro"),
        Repartidor("Paula", zona = "Norte"),
        Repartidor("Diego", zona = "Costa")
    )
) {
    val disponibles: List<Repartidor> = plantilla.toList()

    init {
        require(disponibles.map { it.nombre }.distinct().size == disponibles.size) {
            "Repartidores duplicados"
        }
    }

    private val prioridades: Map<String, List<String>> = mapOf(
        "Centro" to listOf("Centro", "Norte", "Costa"),
        "Norte" to listOf("Norte", "Centro", "Costa"),
        "Costa" to listOf("Costa", "Centro", "Norte")
    )

    fun asignarMasCercano(zonaPedido: String): Repartidor? {
        require(zonaPedido in ReglasEntrega.zonas) { ReglasEntrega.ERROR_ZONA }
        val candidatos = prioridades.getValue(zonaPedido)
        return candidatos.firstNotNullOfOrNull { zona ->
            disponibles.firstOrNull { it.disponible && it.zona == zona }
        }
    }
}
