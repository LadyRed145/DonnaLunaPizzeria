package servicios

import java.math.BigDecimal
import java.time.LocalDate
import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Test

/** Pruebas de integración del modelo y de las operaciones de una sesión. */
class SesionPizzeriaTest {
    private val solicitud = SolicitudPedido(
        "Camila Torres", "Calle del Mar 123", "912345678", "camila@ejemplo.cl",
        mapOf(CatalogoPizzas.margarita to 4), "", "Centro"
    )

    @Test fun confirmacionActualizaRepositoriosCompartidos() {
        val sesion = SesionPizzeria()
        val antes = sesion.productos.consultarExistencias()
        val resultado = sesion.confirmarPedido(solicitud)
        val pedido = resultado.pedido
        assertEquals(1001, pedido.id)
        assertEquals(0, BigDecimal("27000").compareTo(pedido.calcularTotal()))
        assertSame(pedido, sesion.pedidos.buscar(pedido.id))
        assertEquals("Carlos", pedido.repartidor?.nombre)
        assertEquals(antes.getValue("Masa") - 4L, sesion.productos.consultarExistencias().getValue("Masa"))
        assertEquals(ResumenJornada(1, 1, "Camila Torres"), sesion.consultarResumen())
    }

    @Test fun rechazoConservaStockYRegistraResultado() {
        val sesion = SesionPizzeria()
        val antes = sesion.productos.consultarExistencias()
        val resultado = sesion.confirmarPedido(solicitud.copy(cantidades = mapOf(CatalogoPizzas.margarita to 21)))
        assertEquals(EstadoPedido.RECHAZADO, resultado.pedido.estado)
        assertTrue(resultado.faltantes.isNotEmpty())
        assertEquals(antes, sesion.productos.consultarExistencias())
        assertEquals(1, sesion.pedidos.rechazados().size)
        assertEquals(ResumenJornada(1, 1, "Camila Torres"), sesion.consultarResumen())
    }

    @Test fun entradasInvalidasNoAlteranRepositorios() {
        val sesion = SesionPizzeria()
        val antes = sesion.productos.consultarExistencias()
        assertTrue(runCatching { sesion.confirmarPedido(solicitud.copy(nombre = "")) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { sesion.confirmarPedido(solicitud.copy(cantidades = emptyMap())) }.exceptionOrNull() is IllegalArgumentException)
        val otraPizza = sesion.productos.menu.first { it != CatalogoPizzas.margarita }
        val mezclaInvalida = mapOf(CatalogoPizzas.margarita to -1, otraPizza to 2)
        assertTrue(runCatching { sesion.confirmarPedido(solicitud.copy(cantidades = mezclaInvalida)) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(antes, sesion.productos.consultarExistencias())
        assertEquals(ResumenJornada(0, 0, null), sesion.consultarResumen())
    }

    @Test fun promocionYClientesDuplicadosConservanReglas() {
        val sesion = SesionPizzeria()
        val promocion = sesion.confirmarPedido(solicitud.copy(
            cantidades = mapOf(CatalogoPizzas.margarita to 1), fechaPromocion = LocalDate.of(2026, 11, 15)
        ))
        assertEquals(0, BigDecimal("6150").compareTo(promocion.pedido.calcularTotal()))
        sesion.confirmarPedido(solicitud)
        assertEquals(ResumenJornada(1, 2, "Camila Torres"), sesion.consultarResumen())
        assertEquals(ResumenJornada(0, 0, null), SesionPizzeria().consultarResumen())
    }

    @Test fun transicionesLiberanRepartidorYRespetanEstadoTerminal() {
        val sesion = SesionPizzeria()
        val pedido = sesion.confirmarPedido(solicitud).pedido
        for (estado in listOf(EstadoPedido.LISTO, EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO)) {
            assertEquals(ResultadoAvance.ACTUALIZADO, sesion.avanzarEstado(pedido.id))
            assertEquals(estado, pedido.estado)
        }
        assertTrue(requireNotNull(pedido.repartidor).disponible)
        assertEquals(ResultadoAvance.TERMINAL, sesion.avanzarEstado(pedido.id))
        assertEquals(1, sesion.pedidos.completados().size)
    }

    @Test fun pedidoEsperaRepartidorYReintentaTrasLiberacion() {
        val sesion = SesionPizzeria()
        val pedidos = (1..4).map {
            sesion.confirmarPedido(solicitud.copy(cantidades = mapOf(CatalogoPizzas.margarita to 1))).pedido
        }
        val ultimo = pedidos.last()
        assertNull(ultimo.repartidor)
        assertEquals(ResultadoAvance.ACTUALIZADO, sesion.avanzarEstado(ultimo.id))
        assertEquals(ResultadoAvance.SIN_REPARTIDOR, sesion.avanzarEstado(ultimo.id))
        repeat(3) { assertEquals(ResultadoAvance.ACTUALIZADO, sesion.avanzarEstado(pedidos.first().id)) }
        assertEquals(ResultadoAvance.ACTUALIZADO, sesion.avanzarEstado(ultimo.id))
        assertEquals(EstadoPedido.EN_CAMINO, ultimo.estado)
    }
}
