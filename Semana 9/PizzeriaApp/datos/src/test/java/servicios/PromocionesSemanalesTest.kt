package servicios

import modelo.Cliente
import modelo.Pedido
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Cubre el calendario comercial y la elegibilidad de las pizzas promocionadas. */
class PromocionesSemanalesTest {
    @Test fun calendarioCubreTodosLosDiasYSeRepiteCadaSemana() {
        val lunes = LocalDate.of(2026, 12, 7)
        val porcentajes = listOf(15, 15, 15, null, 18, 18, 18)
        for (semana in 0L..5L) {
            porcentajes.forEachIndexed { indice, esperado ->
                val fecha = lunes.plusWeeks(semana).plusDays(indice.toLong())
                assertEquals(esperado, PromocionesService.obtenerPromocion(fecha)?.porcentaje)
            }
        }
    }

    @Test fun cambioDeAnioNoRequiereReconfigurarPromociones() {
        assertNull(PromocionesService.obtenerPromocion(LocalDate.of(2026, 12, 31)))
        assertEquals(18, PromocionesService.obtenerPromocion(LocalDate.of(2027, 1, 1))?.porcentaje)
        assertEquals(15, PromocionesService.obtenerPromocion(LocalDate.of(2027, 1, 4))?.porcentaje)
    }

    @Test fun relojUsaMedianocheDeChileYNoDeUtc() {
        val antes = Clock.fixed(Instant.parse("2026-12-11T02:59:59Z"), ZoneOffset.UTC)
        val despues = Clock.fixed(Instant.parse("2026-12-11T03:00:00Z"), ZoneOffset.UTC)
        assertEquals(LocalDate.of(2026, 12, 10), PromocionesService.fechaActual(antes))
        assertNull(PromocionesService.obtenerPromocion(PromocionesService.fechaActual(antes)))
        assertEquals(18, PromocionesService.obtenerPromocion(PromocionesService.fechaActual(despues))?.porcentaje)
    }

    @Test fun descuentoPorVolumenSeAplicaAntesDeLaPromocion() {
        val cliente = Cliente("Camila", "Calle Central 123", "987654321", "camila@ejemplo.cl")
        val cantidades = mapOf(CatalogoPizzas.margarita to 4)
        for ((fecha, total) in listOf(LocalDate.of(2026, 12, 7) to "22950", LocalDate.of(2026, 12, 11) to "22140")) {
            val pedido = Pedido(1001, cliente, cantidades, promocion = PromocionesService.obtenerPromocion(fecha))
            assertEquals(0, BigDecimal("3000").compareTo(pedido.detalleImportes().descuentoVolumen))
            assertEquals(0, BigDecimal(total).compareTo(pedido.calcularTotal()))
        }
    }
}
