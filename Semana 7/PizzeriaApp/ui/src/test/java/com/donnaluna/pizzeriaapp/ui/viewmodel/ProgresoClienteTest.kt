package com.donnaluna.pizzeriaapp.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pruebas del cálculo de progreso de los campos del cliente. */
class ProgresoClienteTest {
    @Test fun progresoReflejaCamposValidosYRetrocedeSiSeInvalidan() {
        val vm = FlujoPrueba()
        assertEquals(0, vm.registro.camposClienteRevisados())
        vm.registro.editarNombre("Ana")
        assertEquals(1, vm.registro.camposClienteRevisados())
        vm.registro.editarDireccion("Calle del Mar 123")
        assertEquals(2, vm.registro.camposClienteRevisados())
        vm.registro.editarTelefonoCliente("912345678")
        assertEquals(3, vm.registro.camposClienteRevisados())
        vm.registro.editarCorreoCliente("ana@example.com")
        assertEquals(4, vm.registro.camposClienteRevisados())
        vm.registro.editarCorreoCliente("ana@")
        assertEquals(3, vm.registro.camposClienteRevisados())
        vm.registro.editarNombre("123")
        assertEquals(2, vm.registro.camposClienteRevisados())
    }

    @Test fun opcionalesVaciosCuentanAlOmitirlosSinBloquearNavegacion() {
        val vm = FlujoPrueba()
        vm.registro.editarNombre("Ana")
        vm.registro.editarDireccion("Calle del Mar 123")
        assertEquals(2, vm.registro.camposClienteRevisados())
        vm.registro.aceptarTelefonoCliente()
        assertEquals(3, vm.registro.camposClienteRevisados())
        vm.flujo.navegarA(1)
        assertEquals(1, vm.main.pagina)
        assertEquals(4, vm.registro.camposClienteRevisados())
        vm.registro.editarTelefonoCliente("123")
        assertEquals(3, vm.registro.camposClienteRevisados())
        vm.registro.editarTelefonoCliente("")
        assertEquals(3, vm.registro.camposClienteRevisados())
        vm.registro.aceptarTelefonoCliente()
        assertEquals(4, vm.registro.camposClienteRevisados())
    }
}
