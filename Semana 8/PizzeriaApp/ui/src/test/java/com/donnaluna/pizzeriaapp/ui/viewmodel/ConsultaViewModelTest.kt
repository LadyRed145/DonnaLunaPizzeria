package com.donnaluna.pizzeriaapp.ui.viewmodel

import modelo.CategoriaProducto
import org.junit.Assert.*
import org.junit.Test
import repositorios.ProductoRepository
import servicios.CatalogoDonna
import servicios.CatalogoPizzas
import servicios.InventarioService
import utils.Constantes

/** Comprueba selección, cantidades y disponibilidad entre categorías. */
class ConsultaViewModelTest {
    private val repo: ProductoRepository = object : ProductoRepository by InventarioService(100) {}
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

    @Test fun seleccionMixtaConservaCategoriasYDescuentoSoloPizzas() {
        val mixta = ConsultaViewModel(InventarioService(100, CatalogoDonna.menu))
        mixta.agregar(pizza)
        mixta.mostrarCategoria(CategoriaProducto.CAFE)
        repeat(4) { mixta.agregar(CatalogoDonna.cafes[0]) }
        assertEquals(5, mixta.totalProductos())
        assertEquals(1, mixta.totalPizzas())
        assertFalse(mixta.descuentoVolumenDisponible)
        assertEquals(CategoriaProducto.CAFE, mixta.categoriaVisible)
        mixta.mostrarCategoria(CategoriaProducto.DONNA)
        mixta.agregar(CatalogoDonna.donnas[0])
        assertEquals(4, mixta.cantidadDe(CatalogoDonna.cafes[0]))
        assertEquals(6, mixta.totalProductos())
        assertTrue(mixta.validarPasoPizzas())
    }
    @Test fun limiteDeUnidadesIncluyeComplementosYAdmitePedidoSinPizzas() {
        val mixta = ConsultaViewModel(InventarioService(100, CatalogoDonna.menu))
        repeat(Constantes.CANTIDAD_MAXIMA) { mixta.agregar(CatalogoDonna.donnas[0]) }
        mixta.agregar(pizza)
        assertEquals(Constantes.CANTIDAD_MAXIMA, mixta.totalProductos())
        assertEquals(0, mixta.totalPizzas())
        assertFalse(mixta.puedeAgregar())
        assertTrue(mixta.validarPasoPizzas())
    }
    @Test fun piñaCompartidaBloqueaJugoYLiberaAlQuitarPizza() {
        val repo = InventarioService(1, CatalogoDonna.menu)
        val vm = ConsultaViewModel(repo)
        val hawaiana = CatalogoPizzas.hawaiana
        val jugo = CatalogoDonna.jugos[1]
        val antes = repo.consultarExistencias()
        vm.agregar(hawaiana)
        assertFalse(vm.puedeAgregar(jugo))
        assertEquals(mapOf("Piña" to 1L), vm.faltantesAlAgregar(jugo))
        vm.agregar(jugo)
        assertEquals(0, vm.cantidadDe(jugo))
        vm.quitar(hawaiana)
        assertTrue(vm.puedeAgregar(jugo))
        vm.agregar(jugo)
        assertEquals(1, vm.totalProductos())
        assertEquals(antes, repo.consultarExistencias())
    }

    @Test fun lecheCompartidaEntreCapuccinoYBatido() {
        val vm = ConsultaViewModel(InventarioService(2, CatalogoDonna.menu))
        repeat(2) { vm.agregar(CatalogoDonna.cafes[1]) }
        assertFalse(vm.puedeAgregar(CatalogoDonna.batidos[0]))
        assertTrue(vm.puedeAgregar(CatalogoDonna.gaseosas[0]))
        vm.quitar(CatalogoDonna.cafes[1])
        assertTrue(vm.puedeAgregar(CatalogoDonna.batidos[0]))
    }

    @Test fun stockExternoObsoletoBloqueaPasoYPermiteCorregir() {
        val repo = InventarioService(1, CatalogoDonna.menu)
        val vm = ConsultaViewModel(repo)
        val hawaiana = CatalogoPizzas.hawaiana
        vm.agregar(hawaiana)
        assertTrue(vm.validarPasoPizzas())
        repo.confirmarPedido(mapOf(CatalogoDonna.jugos[1] to 1))
        assertFalse(vm.validarPasoPizzas())
        assertEquals(mapOf("Piña" to 1L), vm.faltantesSeleccion)
        vm.quitar(hawaiana)
        vm.agregar(CatalogoDonna.gaseosas[0])
        assertTrue(vm.validarPasoPizzas())
    }

    @Test fun recetaAlternaNoSustituyeElProductoAutorizado() {
        val vm = ConsultaViewModel(InventarioService(1, CatalogoDonna.menu))
        val adulterado = modelo.Producto(pizza.nombre, pizza.precio, mapOf("Piña" to 1))
        vm.agregar(adulterado)
        assertSame(pizza, vm.cantidades.keys.single())
        assertFalse(vm.puedeAgregar(pizza))
    }

}
