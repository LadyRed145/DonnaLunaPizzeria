package com.donnaluna.pizzeriaapp.ui.viewmodel

import org.junit.Assert.*
import org.junit.Test
import repositorios.ProductoRepository
import servicios.CatalogoPizzas
import servicios.InventarioService
import utils.Constantes

/** Pruebas de selección del catálogo, cantidades y descuentos por volumen. */
class ConsultaViewModelTest {
    private val repo: ProductoRepository = object : ProductoRepository by InventarioService(20) {}
    private val vm = ConsultaViewModel(repo)
    private val pizza = CatalogoPizzas.margarita

    @Test fun catalogoSeObtieneDelContratoSinModificarInventario() {
        assertEquals(repo.menu, vm.menu)
        val antes = repo.consultarExistencias()
        vm.agregar(pizza)
        vm.quitar(pizza)
        assertEquals(antes, repo.consultarExistencias())
        assertTrue(vm.cantidades.isEmpty())
    }

    @Test fun limiteGlobalSeRespetaEntreDistintosProductos() {
        repeat(Constantes.CANTIDAD_MAXIMA) { vm.agregar(pizza) }
        vm.agregar(CatalogoPizzas.italiana)
        assertEquals(Constantes.CANTIDAD_MAXIMA, vm.totalPizzas())
        assertFalse(vm.puedeAgregar())
        vm.quitar(pizza)
        vm.agregar(CatalogoPizzas.italiana)
        assertEquals(1, vm.cantidadDe(CatalogoPizzas.italiana))
        assertEquals(Constantes.CANTIDAD_MAXIMA, vm.totalPizzas())
    }

    @Test fun descuentoSigueElUmbralAlAgregarYQuitar() {
        repeat(3) { vm.agregar(pizza) }
        assertFalse(vm.descuentoVolumenDisponible)
        vm.agregar(pizza)
        assertTrue(vm.descuentoVolumenDisponible)
        vm.quitar(pizza)
        assertFalse(vm.descuentoVolumenDisponible)
    }

    @Test fun seleccionExponeCopiaYErrorSeActualizaAlEditar() {
        assertFalse(vm.validarPasoPizzas())
        assertTrue(vm.errorSeleccionVisible)
        vm.agregar(pizza)
        val copia = vm.cantidades
        assertFalse(vm.errorSeleccionVisible)
        vm.agregar(pizza)
        assertEquals(1, copia.getValue(pizza))
        vm.limpiarSeleccion()
        assertTrue(vm.cantidades.isEmpty())
        assertFalse(vm.errorSeleccionVisible)
    }
}
