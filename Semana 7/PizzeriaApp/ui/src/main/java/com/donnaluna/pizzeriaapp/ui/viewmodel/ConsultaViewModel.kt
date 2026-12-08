package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.mutableStateMapOf
import modelo.Producto
import repositorios.ProductoRepository
import utils.esCantidadTotalValida
import utils.esCantidadValida
import utils.porcentajeDescuentoVolumen

/** Selección observable y acceso al catálogo a través del contrato de productos. */
class ConsultaViewModel internal constructor(productos: ProductoRepository) : ViewModel() {
    val menu: List<Producto> = productos.menu.toList()
    private val seleccion = mutableStateMapOf<Producto, Int>()
    val cantidades: Map<Producto, Int> get() = seleccion.toMap()
    var mostrarErrorPizzas by mutableStateOf(false)
        private set

    private val totalSeleccionado by derivedStateOf(structuralEqualityPolicy()) { seleccion.values.sum() }
    private val seleccionValida by derivedStateOf(structuralEqualityPolicy()) { esCantidadTotalValida(seleccion.values) }

    fun totalPizzas(): Int = totalSeleccionado
    fun seleccionPizzasValida(): Boolean = seleccionValida
    val descuentoVolumenDisponible: Boolean get() = porcentajeDescuentoVolumen(totalPizzas().toLong()) > 0
    val errorSeleccionVisible: Boolean get() = mostrarErrorPizzas && !seleccionPizzasValida()
    fun puedeAgregar(): Boolean = esCantidadValida(totalPizzas() + 1)

    fun agregar(producto: Producto) {
        if (producto in menu && puedeAgregar()) {
            seleccion[producto] = (seleccion[producto] ?: 0) + 1
        }
    }

    fun quitar(producto: Producto) {
        val actual = seleccion[producto] ?: return
        if (actual <= 1) seleccion.remove(producto)
        else seleccion[producto] = actual - 1
    }

    internal fun validarPasoPizzas(): Boolean {
        mostrarErrorPizzas = true
        return seleccionPizzasValida()
    }

    internal fun limpiarSeleccion() {
        seleccion.clear()
        mostrarErrorPizzas = false
    }

    fun cantidadDe(producto: Producto): Int = seleccion[producto] ?: 0
}
