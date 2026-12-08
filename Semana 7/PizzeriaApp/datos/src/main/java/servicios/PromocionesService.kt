package servicios

import anotaciones.Promocionable
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.Collections
import modelo.Producto
import modelo.PromocionPedido
import utils.Constantes

/** Reflexión Java sobre getters de Kotlin anotados con @get:Promocionable. */
object PromocionesService {
    private val zonaComercial = ZoneId.of("America/Santiago")

    /** El calendario comercial usa la fecha chilena, incluso si cambia la zona del dispositivo. */
    fun fechaActual(reloj: Clock = Clock.systemUTC()): LocalDate =
        LocalDate.now(reloj.withZone(zonaComercial))

    fun porcentajePara(fecha: LocalDate): Int? = when (fecha.dayOfWeek) {
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY -> Constantes.PORCENTAJE_PROMOCION_SEMANA
        DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> Constantes.PORCENTAJE_PROMOCION_FIN_SEMANA
        DayOfWeek.THURSDAY -> null
    }

    fun fechaEnPromocion(fecha: LocalDate): Boolean = porcentajePara(fecha) != null

    // El catálogo es fijo: la reflexión se ejecuta una sola vez por proceso.
    private val elegibles: Set<Producto> by lazy { buscarProductosAnotados() }

    fun detectarProductosAnotados(): Set<Producto> = elegibles

    private fun buscarProductosAnotados(): Set<Producto> {
        val fuentes = listOf(CatalogoPizzas to CatalogoPizzas.javaClass, SeleccionEspecial() to SeleccionEspecial::class.java)
        val encontrados = linkedSetOf<Producto>()
        for ((instancia, tipo) in fuentes) {
            for (metodo in tipo.methods) {
                if (metodo.getAnnotation(Promocionable::class.java) == null || metodo.parameterCount != 0) continue
                val producto = metodo.invoke(instancia) as? Producto ?: continue
                // Un valor anotado solo es válido si pertenece realmente al catálogo oficial.
                val oficial = CatalogoPizzas.menu.find { it == producto } ?: continue
                require(oficial.precio == producto.precio && oficial.ingredientes == producto.ingredientes)
                encontrados.add(oficial)
            }
        }
        return Collections.unmodifiableSet(encontrados)
    }

    /** Las promociones se repiten cada semana y nunca se superponen. */
    fun obtenerPromocion(fecha: LocalDate): PromocionPedido? =
        porcentajePara(fecha)?.let { PromocionPedido(fecha, it, detectarProductosAnotados()) }
}
