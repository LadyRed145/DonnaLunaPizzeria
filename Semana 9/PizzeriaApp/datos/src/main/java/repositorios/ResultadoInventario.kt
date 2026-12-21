package repositorios

/** Cantidades requeridas, faltantes y disponibles expresadas en porciones. */
data class ResultadoInventario(
    val confirmado: Boolean,
    val requeridos: Map<String, Long>,
    val faltantes: Map<String, Long>,
    val disponiblesAlEvaluar: Map<String, Long>
)
