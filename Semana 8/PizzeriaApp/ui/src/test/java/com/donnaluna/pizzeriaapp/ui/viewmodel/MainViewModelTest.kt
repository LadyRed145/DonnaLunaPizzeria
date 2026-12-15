package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.donnaluna.pizzeriaapp.ui.estado.EstadoResumenDonna
import com.donnaluna.pizzeriaapp.ui.estado.ResumenInicio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import servicios.InventarioService
import servicios.JornadaService
import servicios.ResumenJornada

/** Pruebas del resumen observable y la navegación. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    @get:Rule val reglaLiveData = InstantTaskExecutorRule()
    private val dispatcher = StandardTestDispatcher()
    @Before fun preparar() { Dispatchers.setMain(dispatcher) }
    @After fun limpiar() { Dispatchers.resetMain() }

    @Test fun navegacionIgnoraIndicesInvalidos() {
        val vm = MainViewModel(dispatcher, { ResumenJornada(0, 0, null) }, JornadaService(), InventarioService(20))
        vm.mostrarPagina(2)
        vm.mostrarPagina(4)
        vm.mostrarPagina(-1)
        assertEquals(2, vm.pagina)
        vm.seleccionarPanel(1)
        vm.seleccionarPanel(3)
        assertEquals(1, vm.panelVista)
    }

    @Test fun errorDeResumenConservaUltimoValorYPermiteReintentar() = runTest(dispatcher) {
        var fallar = false
        var datos = ResumenJornada(1, 2, "Camila")
        val vm = MainViewModel(dispatcher, {
            if (fallar) throw IllegalStateException("Consulta fallida")
            datos
        }, JornadaService(), InventarioService(20))
        vm.cargarResumenInicial()
        runCurrent()
        assertEquals(ResumenInicio(1, 2, "Camila"), vm.resumen.value)
        fallar = true
        vm.actualizarResumen()
        runCurrent()
        assertEquals(EstadoResumenDonna.ERROR, vm.estadoResumen)
        assertEquals(ResumenInicio(1, 2, "Camila"), vm.resumen.value)
        assertFalse(vm.confirmacionResumenPendiente)
        fallar = false
        datos = ResumenJornada(2, 3, "Ana")
        vm.actualizarResumen()
        runCurrent()
        assertEquals(EstadoResumenDonna.LISTO, vm.estadoResumen)
        assertEquals(ResumenInicio(2, 3, "Ana"), vm.resumen.value)
        assertTrue(vm.confirmacionResumenPendiente)
    }
    @Test fun inicio_es_destino_inicial_y_regresable() {
        val vm = MainViewModel(dispatcher, { ResumenJornada(0, 0, null) }, JornadaService(), InventarioService(20))
        assertEquals(6, vm.pagina)
        vm.mostrarPagina(0)
        vm.mostrarPagina(6)
        assertEquals(6, vm.pagina)
    }
}
