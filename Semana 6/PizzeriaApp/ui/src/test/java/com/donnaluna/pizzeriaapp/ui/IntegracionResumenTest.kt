package com.donnaluna.pizzeriaapp.ui

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import modelo.EstadoPedido
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import servicios.CatalogoPizzas

/** El dispatcher controlado mantiene la consulta pendiente hasta ejecutar runCurrent(). */
@OptIn(ExperimentalCoroutinesApi::class)
class IntegracionResumenTest {
    @get:Rule val reglaLiveData = InstantTaskExecutorRule()
    private val dispatcher = StandardTestDispatcher()

    @Before fun preparar() { Dispatchers.setMain(dispatcher) }
    @After fun limpiar() { Dispatchers.resetMain() }

    private fun clienteValido(vm: PizzeriaViewModel) {
        vm.nombre = "Camila Torres"
        vm.direccion = "Calle del Mar 123"
        vm.editarTelefonoCliente("912345678")
        vm.editarCorreoCliente("camila@ejemplo.cl")
    }

    @Test fun cargaInicialObservableYNoDuplicada() = runTest(dispatcher) {
        val vm = PizzeriaViewModel(dispatcher)
        assertEquals(EstadoResumenDonna.PENDIENTE, vm.estadoResumen)
        vm.cargarResumenInicial()
        assertEquals(EstadoResumenDonna.CARGANDO, vm.estadoResumen)
        assertTrue(vm.estadoResumen.enCurso)
        val id = vm.idCargaResumen
        vm.cargarResumenInicial()
        assertEquals(id, vm.idCargaResumen)
        runCurrent()
        assertEquals(EstadoResumenDonna.LISTO, vm.estadoResumen)
        assertFalse(vm.estadoResumen.enCurso)
        assertEquals(ResumenInicio(0, 0, null), vm.resumen.value)
        assertTrue(vm.confirmacionResumenPendiente)
        vm.marcarResumenPresentado(id)
        assertFalse(vm.confirmacionResumenPendiente)
    }

    @Test fun actualizarNoDuplicaCargaNiAceptaConfirmacionObsoleta() = runTest(dispatcher) {
        val vm = PizzeriaViewModel(dispatcher)
        vm.cargarResumenInicial()
        runCurrent()
        val inicial = vm.idCargaResumen
        vm.marcarResumenPresentado(inicial)
        vm.actualizarResumen()
        val nueva = vm.idCargaResumen
        assertEquals(inicial + 1L, nueva)
        assertEquals(EstadoResumenDonna.ACTUALIZANDO, vm.estadoResumen)
        vm.actualizarResumen()
        assertEquals(nueva, vm.idCargaResumen)
        assertFalse(vm.confirmacionResumenPendiente)
        runCurrent()
        assertTrue(vm.confirmacionResumenPendiente)
        vm.marcarResumenPresentado(inicial)
        assertTrue(vm.confirmacionResumenPendiente)
        vm.marcarResumenPresentado(nueva)
        assertFalse(vm.confirmacionResumenPendiente)
    }

    @Test fun pedidoReemplazaCargaAnteriorYPublicaDatosReales() = runTest(dispatcher) {
        val vm = PizzeriaViewModel(dispatcher)
        vm.cargarResumenInicial()
        val anterior = vm.idCargaResumen
        clienteValido(vm)
        assertEquals(ResumenInicio(0, 0, null), vm.resumen.value)
        vm.cantidades[CatalogoPizzas.margarita] = 4
        vm.confirmarPedido()
        assertEquals(EstadoResumenDonna.GENERANDO, vm.estadoResumen)
        assertEquals(anterior + 1L, vm.idCargaResumen)
        assertEquals(3, vm.pagina)
        assertTrue(vm.cantidades.isEmpty())
        runCurrent()
        assertEquals(EstadoResumenDonna.LISTO, vm.estadoResumen)
        assertEquals(ResumenInicio(1, 1, "Camila Torres"), vm.resumen.value)
        assertEquals(1001, requireNotNull(vm.ultimoPedido).id)
        assertEquals(0, java.math.BigDecimal("27000").compareTo(requireNotNull(vm.ultimoPedido).calcularTotal()))
    }

    @Test fun avanzarPedidoMantieneProgresoYEstadoTerminal() = runTest(dispatcher) {
        val vm = PizzeriaViewModel(dispatcher)
        clienteValido(vm)
        vm.cantidades[CatalogoPizzas.margarita] = 1
        vm.confirmarPedido()
        runCurrent()
        val pedido = requireNotNull(vm.ultimoPedido)
        assertEquals(EstadoPedido.EN_PREPARACION, pedido.estado)
        assertEquals(1, etapasPedidoDonna(pedido.estado))
        val revisionInicial = vm.revision
        val estados = listOf(EstadoPedido.LISTO, EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO)
        estados.forEachIndexed { indice, estado ->
            vm.avanzarEstado()
            assertEquals(estado, pedido.estado)
            assertEquals(indice + 2, etapasPedidoDonna(pedido.estado))
            assertEquals(revisionInicial + indice + 1, vm.revision)
        }
        vm.avanzarEstado()
        assertEquals(EstadoPedido.ENTREGADO, pedido.estado)
        assertEquals(revisionInicial + 3, vm.revision)
        assertEquals(1, vm.jornada.completados().size)
        assertTrue(requireNotNull(pedido.repartidor).disponible)
        assertEquals(ResumenInicio(1, 1, "Camila Torres"), vm.resumen.value)
    }

    @Test fun rechazoNoReduceStockNiSimulaEntrega() = runTest(dispatcher) {
        val vm = PizzeriaViewModel(dispatcher)
        clienteValido(vm)
        val antes = vm.inventario.consultarExistencias()
        vm.cantidades[CatalogoPizzas.margarita] = 21
        vm.confirmarPedido()
        runCurrent()
        val pedido = requireNotNull(vm.ultimoPedido)
        assertEquals(EstadoPedido.RECHAZADO, pedido.estado)
        assertEquals(0, etapasPedidoDonna(pedido.estado))
        assertEquals(antes, vm.inventario.consultarExistencias())
        assertEquals(1, vm.jornada.rechazados().size)
        assertEquals(0, vm.jornada.completados().size)
        vm.avanzarEstado()
        assertEquals(EstadoPedido.RECHAZADO, pedido.estado)
    }

    @Test fun fechaInvalidaNoRegistraPedidoNiDisparaCarga() = runTest(dispatcher) {
        val vm = PizzeriaViewModel(dispatcher)
        clienteValido(vm)
        vm.cantidades[CatalogoPizzas.margarita] = 1
        vm.navegarA(2)
        vm.usarPromocion = true
        vm.fechaPromocion = "2026-02-30"
        vm.confirmarPedido()
        assertTrue(vm.mostrarErrorFecha)
        assertEquals(2, vm.pagina)
        assertEquals(0, vm.jornada.cantidadRegistrada())
        assertEquals(0, vm.registroClientes.cantidadRegistrada())
        assertEquals(0L, vm.idCargaResumen)
        assertNull(vm.ultimoPedido)
    }

    @Test fun menuPermiteConsultarPanelYConservaFormularioYSeleccion() = runTest(dispatcher) {
        val vm = PizzeriaViewModel(dispatcher)
        vm.navegarA(3)
        assertEquals(3, vm.pagina)
        vm.navegarA(0)
        clienteValido(vm)
        vm.navegarA(1)
        vm.cantidades[CatalogoPizzas.margarita] = 2
        vm.navegarA(2)
        assertEquals(2, vm.pagina)
        vm.navegarA(3)
        vm.navegarA(0)
        assertEquals("Camila Torres", vm.nombre)
        assertEquals(4, vm.camposClienteRevisados())
        assertEquals(2, vm.totalPizzas())
        vm.navegarA(2)
        assertEquals(2, vm.pagina)
    }
}
