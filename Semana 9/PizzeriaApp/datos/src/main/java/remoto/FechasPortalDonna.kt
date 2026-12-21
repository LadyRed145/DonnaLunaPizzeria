package remoto

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dos estimaciones distintas, calculadas desde el mismo reloj. */
data class EstimacionesDonna(val preparacion: String, val entrega: String)

/** Los instantes de PostgreSQL se almacenan en UTC; la operación comercial usa Santiago. */
object FechasPortalDonna {
    private val zona = ZoneId.of("America/Santiago")
    private val formato = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-CL"))
    fun mostrar(fecha: String): String = if (fecha.isBlank()) "" else runCatching {
        OffsetDateTime.parse(fecha).atZoneSameInstant(zona).format(formato)
    }.getOrDefault("Fecha no disponible")
    fun entrega(minutos: String, anterior: String, ahora: Instant = Instant.now()): String =
        if (minutos.isBlank()) anterior
        else minutos.toLongOrNull()?.takeIf { it in 1..1440 }?.let { ahora.plusSeconds(it * 60).toString() } ?: "INVALIDA"
    fun estimar(preparacionMin: String, entregaMin: String, preparacionAnterior: String, entregaAnterior: String,
                ahora: Instant = Instant.now()): EstimacionesDonna =
        EstimacionesDonna(entrega(preparacionMin, preparacionAnterior, ahora), entrega(entregaMin, entregaAnterior, ahora))

    fun tiemposValidos(preparacion: String, entrega: String): Boolean = runCatching {
        val p = preparacion.takeIf(String::isNotBlank)?.let { OffsetDateTime.parse(it).toInstant() }
        val e = entrega.takeIf(String::isNotBlank)?.let { OffsetDateTime.parse(it).toInstant() }
        p == null || e == null || !p.isAfter(e)
    }.getOrDefault(false)
}
