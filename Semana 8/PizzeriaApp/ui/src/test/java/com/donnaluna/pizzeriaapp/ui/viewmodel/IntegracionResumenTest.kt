package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.donnaluna.pizzeriaapp.ui.componentes.etapasPedidoDonna
import com.donnaluna.pizzeriaapp.ui.estado.EstadoResumenDonna
import com.donnaluna.pizzeriaapp.ui.estado.ResumenInicio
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

    private fun clienteValido(vm: FlujoPrueba) {
        vm.registro.editarNombre("Camila Torres")
        vm.registro.editarDireccion("Calle del Mar 123")
        vm.registro.editarTelefonoCliente("912345678")
        vm.registro.editarCorreoCliente("camila@ejemplo.cl")
    }

    @Test fun cargaInicialObservableYNoDuplicada() = runTest(dispatcher) {
        val vm = FlujoPrueba(dispatcher)
        assertEquals(EstadoResumenDonna.PENDIENTE, vm.main.estadoResumen)
        vm.main.cargarResumenInicial()
        assertEquals(EstadoResumenDonna.CARGANDO, vm.main.estadoResumen)
        assertTrue(vm.main.estadoResumen.enCurso)
        val id = vm.main.idCargaResumen
        vm.main.cargarResumenInicial()
        assertEquals(id, vm.main.idCargaResumen)
        runCurrent()
        assertEquals(EstadoResumenDonna.LISTO, vm.main.estadoResumen)
        assertFalse(vm.main.estadoResumen.enCurso)
        assertEquals(ResumenInicio(0, 0, null), vm.main.resumen.value)
        assertTrue(vm.main.confirmacionResumenPendiente)
        vm.main.marcarResumenPresentado(id)
        assertFalse(vm.main.confirmacionResumenPendiente)
    }

    @Test fun actualizarNoDuplicaCargaNiAceptaConfirmacionObsoleta() = runTest(dispatcher) {
        val vm = FlujoPrueba(dispatcher)
        vm.main.cargarResumenInicial()
        runCurrent()
        val inicial = vm.main.idCargaResumen
        vm.main.marcarResumenPresentado(inicial)
        vm.main.actualizarResumen()
        val nueva = vm.main.idCargaResumen
        assertEquals(inicial + 1L, nueva)
        assertEquals(EstadoResumenDonna.ACTUALIZANDO, vm.main.estadoResumen)
        vm.main.actualizarResumen()
        assertEquals(nueva, vm.main.idCargaResumen)
        assertFalse(vm.main.confirmacionResumenPendiente)
        runCurrent()
        assertTrue(vm.main.confirmacionResumenPendiente)
        vm.main.marcarResumenPresentado(inicial)
        assertTrue(vm.main.confirmacionResumenPendiente)
        vm.main.marcarResumenPresentado(nueva)
        assertFalse(vm.main.confirmacionResumenPendiente)
    }

    @Test fun pedidoReemplazaCargaAnteriorYPublicaDatosReales() = runTest(dispatcher) {
        val vm = FlujoPrueba(dispatcher)
        vm.main.cargarResumenInicial()
        val anterior = vm.main.idCargaResumen
        clienteValido(vm)
        assertEquals(ResumenInicio(0, 0, null), vm.main.resumen.value)
        repeat(4) { vm.consulta.agregar(CatalogoPizzas.margarita) }
        vm.flujo.confirmarPedido()
        assertEquals(EstadoResumenDonna.GENERANDO, vm.main.estadoResumen)
        assertEquals(anterior + 1L, vm.main.idCargaResumen)
        assertEquals(3, vm.main.pagina)
        assertTrue(vm.consulta.cantidades.isEmpty())
        runCurrent()
        assertEquals(EstadoResumenDonna.LISTO, vm.main.estadoResumen)
        assertEquals(ResumenInicio(1, 1, "Camila Torres"), vm.main.resumen.value)
        assertEquals(1001, requireNotNull(vm.registro.pedidoVisible).id)
        assertEquals(1, vm.main.panel.pedidos)
        assertTrue(vm.registro.confirmacionPedidoVisible)
        assertEquals(vm.sesion.productos.consultarExistencias(), vm.main.panel.existencias)
        assertEquals(utils.formatearPesos(java.math.BigDecimal("27000")), vm.registro.pedidoVisible?.total)
        assertEquals(0, java.math.BigDecimal("27000").compareTo(requireNotNull(vm.sesion.pedidos.buscar(1001)).calcularTotal()))
    }

    @Test fun avanzarPedidoMantieneProgresoYEstadoTerminal() = runTest(dispatcher) {
        val vm = FlujoPrueba(dispatcher)
        clienteValido(vm)
        repeat(1) { vm.consulta.agregar(CatalogoPizzas.margarita) }
        vm.flujo.confirmarPedido()
        runCurrent()
        val pedido = requireNotNull(vm.sesion.pedidos.buscar(1001))
        assertEquals(EstadoPedido.EN_PREPARACION, pedido.estado)
        assertEquals(1, etapasPedidoDonna(pedido.estado))
        assertTrue(vm.registro.confirmacionPedidoVisible)
        val revisionInicial = vm.registro.revision
        val estados = listOf(EstadoPedido.LISTO, EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO)
        estados.forEachIndexed { indice, estado ->
            vm.flujo.avanzarEstado()
            assertEquals(estado, pedido.estado)
            assertEquals(estado, vm.registro.pedidoVisible?.estado)
            assertFalse(vm.registro.confirmacionPedidoVisible)
            assertEquals(indice + 2, etapasPedidoDonna(pedido.estado))
            assertEquals(revisionInicial + indice + 1, vm.registro.revision)
        }
        vm.flujo.avanzarEstado()
        assertEquals(EstadoPedido.ENTREGADO, pedido.estado)
        assertEquals(revisionInicial + 3, vm.registro.revision)
        assertEquals(1, vm.sesion.pedidos.completados().size)
        assertEquals(1, vm.main.panel.completados)
        assertFalse(requireNotNull(vm.registro.pedidoVisible).puedeAvanzar)
        assertTrue(requireNotNull(pedido.repartidor).disponible)
        assertEquals(ResumenInicio(1, 1, "Camila Torres"), vm.main.resumen.value)
    }

    @Test fun rechazoNoReduceStockNiSimulaEntrega() = runTest(dispatcher) {
        val vm = FlujoPrueba(dispatcher)
        clienteValido(vm)
        val antes = vm.sesion.productos.consultarExistencias()
        // Un cliente normal ya no puede crear este borrador desde el menú.
        // Conservamos la regresión de la última defensa simulando una solicitud directa.
        vm.registro.solicitarConfirmacion(mapOf(CatalogoPizzas.margarita to 21)) {
            vm.main.actualizarPanel()
            vm.main.pedidoRegistrado()
        }
        runCurrent()
        val pedido = requireNotNull(vm.sesion.pedidos.buscar(1001))
        assertEquals(EstadoPedido.RECHAZADO, pedido.estado)
        assertEquals(0, etapasPedidoDonna(pedido.estado))
        assertEquals(antes, vm.sesion.productos.consultarExistencias())
        assertEquals(1, vm.sesion.pedidos.rechazados().size)
        assertEquals(1, vm.main.panel.rechazados)
        assertFalse(vm.registro.confirmacionPedidoVisible)
        assertEquals(antes, vm.main.panel.existencias)
        assertFalse(requireNotNull(vm.registro.pedidoVisible).puedeAvanzar)
        assertEquals(0, vm.sesion.pedidos.completados().size)
        vm.flujo.avanzarEstado()
        assertEquals(EstadoPedido.RECHAZADO, pedido.estado)
    }

    @Test fun juevesPermiteConfirmarSinPromocionYActualizaPanel() = runTest(dispatcher) {
        val vm = FlujoPrueba(dispatcher)
        clienteValido(vm)
        vm.consulta.agregar(CatalogoPizzas.margarita)
        vm.flujo.navegarA(2)
        vm.flujo.confirmarPedido()
        runCurrent()
        assertNull(vm.registro.porcentajePromocion)
        assertEquals(3, vm.main.pagina)
        assertEquals(1, vm.sesion.pedidos.cantidadRegistrada())
        val pedido = requireNotNull(vm.sesion.pedidos.buscar(1001))
        assertNull(pedido.promocion)
        assertEquals(0, java.math.BigDecimal("7500").compareTo(pedido.calcularTotal()))
        assertEquals(1, vm.main.panel.pedidos)
    }

    @Test fun menuPermiteConsultarPanelYConservaFormularioYSeleccion() = runTest(dispatcher) {
        val vm = FlujoPrueba(dispatcher)
        vm.flujo.navegarA(3)
        assertEquals(3, vm.main.pagina)
        vm.flujo.navegarA(0)
        clienteValido(vm)
        vm.flujo.navegarA(1)
        repeat(2) { vm.consulta.agregar(CatalogoPizzas.margarita) }
        vm.flujo.navegarA(2)
        assertEquals(2, vm.main.pagina)
        vm.flujo.navegarA(3)
        vm.flujo.navegarA(0)
        assertEquals("Camila Torres", vm.registro.nombre)
        assertEquals(4, vm.registro.camposClienteRevisados())
        assertEquals(2, vm.consulta.totalPizzas())
        vm.flujo.navegarA(2)
        assertEquals(2, vm.main.pagina)
    }
}
