package com.donnaluna.pizzeriaapp.ui.viewmodel

import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Test
import servicios.CatalogoPizzas
import servicios.ResultadoAvance
import servicios.SesionPizzeria
import servicios.SolicitudPedido
import java.math.BigDecimal
import java.time.LocalDate

/** Comprueba validación, confirmación, recuperación de errores y estado de presentación. */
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

    @Test fun entregaInvalidaBloqueaLlamadaYPermiteCorregir() {
        val sesion = SesionPizzeria()
        var llamadas = 0
        val vm = RegistroViewModel({ entrada -> llamadas++; sesion.confirmarPedido(entrada) }, sesion::avanzarEstado)
        completar(vm)
        vm.seleccionarZona("Otra")
        vm.editarNotas("x".repeat(301))
        assertFalse(vm.erroresEntrega.esValido)
        assertFalse(vm.confirmarPedido(mapOf(pizza to 1)))
        vm.seleccionarZona("Costa")
        assertFalse(vm.confirmarPedido(mapOf(pizza to 1)))
        assertEquals(0, llamadas)
        vm.editarNotas("Sin cortar")
        assertTrue(vm.confirmarPedido(mapOf(pizza to 1)))
        assertEquals(1, llamadas)
    }

    @Test fun confirmacionDirectaNoOmiteClienteNiCantidades() {
        val sesion = SesionPizzeria()
        var llamadas = 0
        val vm = RegistroViewModel({ entrada -> llamadas++; sesion.confirmarPedido(entrada) }, sesion::avanzarEstado)
        assertFalse(vm.confirmarPedido(mapOf(pizza to 1)))
        completar(vm)
        vm.editarCorreoCliente("mal")
        assertFalse(vm.confirmarPedido(mapOf(pizza to 1)))
        vm.editarCorreoCliente("")
        assertFalse(vm.confirmarPedido(emptyMap()))
        assertFalse(vm.confirmarPedido(mapOf(pizza to 101)))
        assertEquals(0, llamadas)
        assertTrue(vm.confirmarPedido(mapOf(pizza to 1)))
        assertEquals(1, llamadas)
    }
    @Test fun reintentoConservaClaveYCompraNuevaRecibeOtra() {
        val sesion = SesionPizzeria()
        val claves = mutableListOf<java.util.UUID?>()
        var callbacks = 0
        val vm = RegistroViewModel({ entrada ->
            claves.add(entrada.identificadorConfirmacion)
            if (claves.size == 1) throw IllegalStateException("Fallo antes de guardar")
            sesion.confirmarPedido(entrada)
        }, sesion::avanzarEstado)
        completar(vm)
        repeat(3) { vm.solicitarConfirmacion(mapOf(pizza to 1)) { callbacks++ } }
        assertNotNull(claves[0])
        assertEquals(claves[0], claves[1])
        assertNotEquals(claves[1], claves[2])
        assertEquals(2, callbacks)
        assertEquals(2, sesion.consultarResumen().totalPedidos)
    }

    @Test fun reintentoTrasRespuestaPerdidaNoDuplicaPedido() {
        val sesion = SesionPizzeria()
        var callbacks = 0
        val vm = RegistroViewModel({ entrada ->
            sesion.confirmarPedido(entrada)
            throw IllegalStateException("Respuesta interrumpida")
        }, sesion::avanzarEstado)
        completar(vm)
        vm.solicitarConfirmacion(mapOf(pizza to 1)) { callbacks++ }
        val antes = sesion.estado.value
        vm.solicitarConfirmacion(mapOf(pizza to 1)) { callbacks++ }
        assertEquals(0, callbacks)
        assertEquals(antes, sesion.estado.value)
        assertEquals(1, sesion.consultarResumen().totalPedidos)
        assertTrue(vm.aviso.contains("pedido #1001"))
        assertFalse(vm.guardando)
    }

}
