package com.donnaluna.pizzeriaapp.ui.viewmodel

import org.junit.Assert.*
import org.junit.Test

/** Regresión: no se puede saltar la validación con botones ni con el menú global. */
class NavegacionClienteTest {
    @Test fun clienteVacioNoPuedeIrAPizzas() {
        val vm = FlujoPrueba()
        vm.flujo.navegarA(1)
        assertEquals(0, vm.main.pagina)
        assertTrue(vm.registro.mostrarErroresCliente)
        assertNotNull(vm.registro.erroresCliente.primerError())
    }

    @Test fun clienteInvalidoNoPuedeSaltarAEntrega() {
        val vm = FlujoPrueba()
        vm.registro.editarNombre("Ana")
        vm.registro.editarDireccion("X")
        vm.flujo.navegarA(2)
        assertEquals(0, vm.main.pagina)
    }

    @Test fun clienteValidoPuedeAvanzarAPizzasPeroNoAEntregaSinSeleccion() {
        val vm = FlujoPrueba()
        vm.registro.editarNombre("Ana")
        vm.registro.editarDireccion("Av. Siempre Viva 123")
        vm.flujo.navegarA(1)
        assertEquals(1, vm.main.pagina)
        vm.flujo.navegarA(2)
        assertEquals(1, vm.main.pagina)
        assertTrue(vm.consulta.mostrarErrorPizzas)
    }

    @Test fun noSePuedeAvanzarConCorreoErroneoAunqueLosObligatoriosSeanValidos() {
        val vm = FlujoPrueba()
        vm.registro.editarNombre("Ana")
        vm.registro.editarDireccion("Calle del Mar 123")
        vm.registro.editarCorreoCliente("ana@")
        vm.flujo.navegarA(1)
        assertEquals(0, vm.main.pagina)
        assertNotNull(vm.registro.erroresCliente.correo)
    }

    @Test fun corregirCamposPermiteAvanzarSinRecrearViewModel() {
        val vm = FlujoPrueba()
        vm.flujo.navegarA(1)
        assertEquals(0, vm.main.pagina)
        vm.registro.editarNombre("Ana")
        vm.registro.editarDireccion("Calle del Mar 123")
        vm.flujo.navegarA(1)
        assertEquals(1, vm.main.pagina)
    }
    @Test fun eventosNoPermitenCantidadesInvalidasNiSaltarEntrega() {
        val vm = FlujoPrueba()
        vm.registro.editarNombre("Ana")
        vm.registro.editarDireccion("Calle del Mar 123")
        vm.flujo.navegarA(1)
        vm.consulta.quitar(vm.consulta.menu[0])
        assertEquals(0, vm.consulta.totalPizzas())
        vm.flujo.navegarA(2)
        assertEquals(1, vm.main.pagina)
        assertTrue(vm.consulta.mostrarErrorPizzas)
        repeat(utils.Constantes.CANTIDAD_MAXIMA + 1) { vm.consulta.agregar(vm.consulta.menu[1]) }
        assertEquals(utils.Constantes.STOCK_INICIAL_INGREDIENTE, vm.consulta.totalPizzas())
        assertTrue(vm.consulta.seleccionPizzasValida())
        vm.flujo.navegarA(2)
        assertEquals(2, vm.main.pagina)
    }
}
