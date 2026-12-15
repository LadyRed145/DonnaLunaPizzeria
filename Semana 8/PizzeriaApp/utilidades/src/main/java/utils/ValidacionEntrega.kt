package utils

/** Contrato único para las zonas habilitadas y las notas opcionales de un pedido nuevo. */
object ReglasEntrega {
    val zonas: List<String> = java.util.Collections.unmodifiableList(listOf("Centro", "Norte", "Costa"))
    const val MAX_NOTAS = 300
    const val ERROR_ZONA = "Selecciona una zona de entrega válida."
    const val ERROR_NOTAS_LONGITUD = "Las notas admiten hasta 300 caracteres."
    const val ERROR_NOTAS_CONTROLES = "Las notas contienen caracteres no permitidos."
}

/** Errores independientes de zona y notas, compartidos entre la UI y el dominio. */
data class ErroresEntrega(val zona: String?, val notas: String?) {
    val esValido: Boolean get() = primerError() == null
    fun primerError(): String? = zona ?: notas
}

/** Se valida la entrada original antes de normalizarla. Se permiten saltos de línea en notas. */
fun revisarEntrega(zona: String, notas: String): ErroresEntrega = ErroresEntrega(
    zona = if (zona in ReglasEntrega.zonas) null else ReglasEntrega.ERROR_ZONA,
    notas = when {
        notas.length > ReglasEntrega.MAX_NOTAS -> ReglasEntrega.ERROR_NOTAS_LONGITUD
        !textoSinControles(notas, multilinea = true) -> ReglasEntrega.ERROR_NOTAS_CONTROLES
        else -> null
    }
)
