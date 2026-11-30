package com.donnaluna.pizzeriaapp.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgresoClienteTest {
    @Test fun progresoReflejaCamposValidosYRetrocedeSiSeInvalidan() {
        val vm = PizzeriaViewModel()
        assertEquals(0, vm.camposClienteRevisados())
        vm.nombre = "Ana"
        assertEquals(1, vm.camposClienteRevisados())
        vm.direccion = "Calle del Mar 123"
        assertEquals(2, vm.camposClienteRevisados())
        vm.editarTelefonoCliente("912345678")
        assertEquals(3, vm.camposClienteRevisados())
        vm.editarCorreoCliente("ana@example.com")
        assertEquals(4, vm.camposClienteRevisados())
        vm.editarCorreoCliente("ana@")
        assertEquals(3, vm.camposClienteRevisados())
        vm.nombre = "123"
        assertEquals(2, vm.camposClienteRevisados())
    }

    @Test fun opcionalesVaciosCuentanAlOmitirlosSinBloquearNavegacion() {
        val vm = PizzeriaViewModel()
        vm.nombre = "Ana"
        vm.direccion = "Calle del Mar 123"
        assertEquals(2, vm.camposClienteRevisados())
        vm.aceptarTelefonoCliente()
        assertEquals(3, vm.camposClienteRevisados())
        vm.navegarA(1)
        assertEquals(1, vm.pagina)
        assertEquals(4, vm.camposClienteRevisados())
        vm.editarTelefonoCliente("123")
        assertEquals(3, vm.camposClienteRevisados())
        vm.editarTelefonoCliente("")
        assertEquals(3, vm.camposClienteRevisados())
        vm.aceptarTelefonoCliente()
        assertEquals(4, vm.camposClienteRevisados())
    }
}
