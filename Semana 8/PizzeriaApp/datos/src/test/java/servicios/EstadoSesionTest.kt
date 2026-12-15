package servicios

import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Comprueba que las proyecciones observables reflejen operaciones de sesión coherentes. */
class EstadoSesionTest {
    private val solicitud = SolicitudPedido("Camila Torres", "Calle del Mar 123", "912345678",
        "camila@ejemplo.cl", mapOf(CatalogoPizzas.margarita to 1), "", "Centro")

    @Test fun confirmacionPublicaPedidoStockYRepartidorJuntos() {
        val sesion = SesionPizzeria()
        val antes = sesion.estado.value
        val pedido = sesion.confirmarPedido(solicitud).pedido
        val despues = sesion.estado.value
        assertEquals(1, despues.resumen.totalPedidos)
        assertEquals(pedido.id, despues.pedidos.single().id)
        assertEquals(antes.existencias.getValue("Masa") - 1, despues.existencias.getValue("Masa"))
        assertFalse(despues.repartidores.single { it.nombre == "Carlos" }.disponible)
        assertTrue(antes.pedidos.isEmpty())
        assertTrue(antes.repartidores.all { it.disponible })
    }

    @Test fun cambiosPublicanEstadoSinModificarFotografiasAnteriores() {
        val sesion = SesionPizzeria()
        val id = sesion.confirmarPedido(solicitud).pedido.id
        val inicial = sesion.estado.value
        repeat(3) { assertEquals(ResultadoAvance.ACTUALIZADO, sesion.avanzarEstado(id)) }
        val final = sesion.estado.value
        assertEquals(EstadoPedido.EN_PREPARACION, inicial.pedidos.single().estado)
        assertEquals(EstadoPedido.ENTREGADO, final.pedidos.single().estado)
        assertTrue(final.repartidores.all { it.disponible })
        assertEquals(ResultadoAvance.TERMINAL, sesion.avanzarEstado(id))
        assertSame(final, sesion.estado.value)
    }

    @Test fun solicitudInvalidaNoPublicaYRechazoNoDescuentaStock() {
        val sesion = SesionPizzeria()
        val inicial = sesion.estado.value
        assertThrows(IllegalArgumentException::class.java) { sesion.confirmarPedido(solicitud.copy(nombre = "")) }
        assertSame(inicial, sesion.estado.value)
        sesion.confirmarPedido(solicitud.copy(cantidades = mapOf(CatalogoPizzas.margarita to 21)))
        assertEquals(EstadoPedido.RECHAZADO, sesion.estado.value.pedidos.single().estado)
        assertEquals(inicial.existencias, sesion.estado.value.existencias)
    }

    @Test fun confirmacionesConcurrentesMantienenIdsYStockConsistentes() {
        val sesion = SesionPizzeria()
        val ejecutor = Executors.newFixedThreadPool(4)
        val inicio = CountDownLatch(1)
        try {
            val tareas = (1..8).map {
                ejecutor.submit<Int> { inicio.await(); sesion.confirmarPedido(solicitud).pedido.id }
            }
            inicio.countDown()
            val ids = tareas.map { it.get(5, TimeUnit.SECONDS) }
            assertEquals(8, ids.toSet().size)
            val estado = sesion.estado.value
            assertEquals(8, estado.resumen.totalPedidos)
            assertEquals(ids.toSet(), estado.pedidos.map { it.id }.toSet())
            assertEquals(estado.stockInicial.toLong() - 8L, estado.existencias.getValue("Masa"))
            assertEquals(3, estado.repartidores.count { !it.disponible })
        } finally { ejecutor.shutdownNow() }
    }
}
