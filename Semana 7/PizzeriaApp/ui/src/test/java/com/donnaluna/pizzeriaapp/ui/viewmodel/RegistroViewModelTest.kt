package com.donnaluna.pizzeriaapp.ui.viewmodel

import java.time.LocalDate
import java.math.BigDecimal
import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Test
import servicios.CatalogoPizzas
import servicios.SesionPizzeria
import servicios.SolicitudPedido
import servicios.ResultadoAvance

/** Pruebas del registro, la delegación al modelo y el estado de presentación. */
class RegistroViewModelTest {
    private val pizza = CatalogoPizzas.margarita
    private fun completar(vm: RegistroViewModel) {
        vm.editarNombre("Camila Torres")
        vm.editarDireccion("Calle del Mar 123")
    }

    @Test fun confirmacionReleeLaFechaYAplicaPromocionVigente() {
        val sesion = SesionPizzeria()
        var fecha = LocalDate.of(2026, 12, 10)
        var llamadas = 0
        val vm = RegistroViewModel({ solicitud -> llamadas++; sesion.confirmarPedido(solicitud) }, sesion::avanzarEstado, { fecha })
        completar(vm)
        assertNull(vm.porcentajePromocion)
        fecha = fecha.plusDays(1)
        assertTrue(vm.confirmarPedido(mapOf(pizza to 1)))
        assertEquals(1, llamadas)
        assertEquals(fecha, vm.fechaPromocion)
        assertEquals(18, vm.porcentajePromocion)
        assertEquals(0, BigDecimal("6150").compareTo(requireNotNull(sesion.pedidos.buscar(1001)).calcularTotal()))
        assertTrue(vm.confirmacionPedidoVisible)
    }

    @Test fun vistaRefrescaPromocionesSinConfirmarNiRegistrarPedidos() {
        val sesion = SesionPizzeria()
        var fecha = LocalDate.of(2026, 12, 9)
        val vm = RegistroViewModel(sesion::confirmarPedido, sesion::avanzarEstado, { fecha })
        assertEquals(15, vm.porcentajePromocion)
        fecha = fecha.plusDays(1)
        vm.actualizarPromocion()
        assertNull(vm.porcentajePromocion)
        fecha = fecha.plusDays(1)
        vm.actualizarPromocion()
        assertEquals(18, vm.porcentajePromocion)
        assertEquals(0, sesion.pedidos.cantidadRegistrada())
    }

    @Test fun errorDelModeloSePublicaSinSimularConfirmacion() {
        val vm = RegistroViewModel({ throw IllegalStateException("Servicio no disponible") }, { ResultadoAvance.TERMINAL }, { LocalDate.of(2026, 12, 10) })
        completar(vm)
        assertFalse(vm.confirmarPedido(mapOf(pizza to 1)))
        assertEquals("Servicio no disponible", vm.aviso)
        assertNull(vm.pedidoVisible)
        assertFalse(vm.confirmacionPedidoVisible)
        assertEquals(0, vm.revision)
    }

    @Test fun formularioDelegaDatosYPresentaResultadoDelModelo() {
        val sesion = SesionPizzeria()
        var solicitud: SolicitudPedido? = null
        val vm = RegistroViewModel({ entrada -> solicitud = entrada; sesion.confirmarPedido(entrada) }, sesion::avanzarEstado, { LocalDate.of(2026, 12, 10) })
        completar(vm)
        vm.editarNotas("Sin cortar")
        vm.seleccionarZona("Costa")
        assertTrue(vm.confirmarPedido(mapOf(pizza to 2)))
        assertEquals("Costa", solicitud?.zona)
        assertEquals("Sin cortar", solicitud?.notas)
        assertEquals(mapOf(pizza to 2), solicitud?.cantidades)
        assertEquals(EstadoPedido.EN_PREPARACION, vm.pedidoVisible?.estado)
        assertEquals(1, vm.revision)
        vm.avanzarEstado()
        assertEquals(EstadoPedido.LISTO, vm.pedidoVisible?.estado)
        assertFalse(vm.confirmacionPedidoVisible)
    }
}
