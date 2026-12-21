package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.lifecycle.ViewModel
import modelo.CategoriaProducto
import modelo.Producto
import repositorios.ProductoRepository
import servicios.DisponibilidadInventario
import utils.Constantes
import utils.esCantidadTotalValida
import utils.esCantidadValida
import utils.porcentajeDescuentoVolumen

/** Selección observable y acceso al catálogo a través del contrato de productos. */
class ConsultaViewModel internal constructor(
    productos: ProductoRepository,
    private val leerExistencias: () -> Map<String, Long> = productos::consultarExistencias
) : ViewModel() {
    val menu: List<Producto> = productos.menu.toList()
    var categoriaVisible by mutableStateOf(CategoriaProducto.PIZZA)
        private set
    fun mostrarCategoria(categoria: CategoriaProducto) {
        if (menu.any { it.categoria == categoria }) categoriaVisible = categoria
    }

    private val seleccion = mutableStateMapOf<Producto, Int>()
    val cantidades: Map<Producto, Int> get() = seleccion.toMap()
    var mostrarErrorPizzas by mutableStateOf(false)
        private set

    private val totalSeleccionado by derivedStateOf(structuralEqualityPolicy()) { seleccion.values.sum() }
    private var existencias by mutableStateOf(leerExistencias().toMap())
    internal fun actualizarExistencias(nuevas: Map<String, Long>) {
        if (existencias != nuevas) existencias = nuevas.toMap()
    }
    private val requeridos by derivedStateOf(structuralEqualityPolicy()) {
        if (seleccion.isEmpty()) emptyMap() else DisponibilidadInventario.requeridos(seleccion.toMap())
    }
    val faltantesSeleccion by derivedStateOf(structuralEqualityPolicy()) {
        DisponibilidadInventario.faltantes(requeridos, existencias)
    }
    private val seleccionValida by derivedStateOf(structuralEqualityPolicy()) {
        esCantidadTotalValida(seleccion.values) && faltantesSeleccion.isEmpty()
    }
    val errorSeleccion: String get() = if (faltantesSeleccion.isNotEmpty())
        "Stock insuficiente: " + faltantesSeleccion.entries.joinToString(", ") { "${it.key} (${it.value})" }
        else Constantes.MENSAJE_CANTIDAD_TOTAL

    fun totalProductos(): Int = totalSeleccionado
    fun totalPizzas(): Int = seleccion.entries.sumOf { (producto, cantidad) ->
        if (producto.categoria == CategoriaProducto.PIZZA) cantidad else 0
    }
    fun seleccionPizzasValida(): Boolean = seleccionValida
    val descuentoVolumenDisponible: Boolean get() = porcentajeDescuentoVolumen(totalPizzas().toLong()) > 0
    val errorSeleccionVisible: Boolean get() = mostrarErrorPizzas && !seleccionPizzasValida()
    fun puedeAgregar(): Boolean = esCantidadValida(totalProductos() + 1)

    fun faltantesAlAgregar(producto: Producto): Map<String, Long> =
        DisponibilidadInventario.faltantesAlAgregar(producto, requeridos, existencias)

    fun puedeAgregar(producto: Producto): Boolean = puedeAgregar() && producto in menu &&
        faltantesSeleccion.isEmpty() && faltantesAlAgregar(producto).isEmpty()

    fun agregar(producto: Producto) {
        actualizarExistencias(leerExistencias())
        val autorizado = menu.firstOrNull { it == producto } ?: return
        if (puedeAgregar(autorizado)) {
            seleccion[autorizado] = (seleccion[autorizado] ?: 0) + 1
        }
    }

    fun quitar(producto: Producto) {
        val actual = seleccion[producto] ?: return
        if (actual <= 1) seleccion.remove(producto)
        else seleccion[producto] = actual - 1
    }

    internal fun validarPasoPizzas(): Boolean {
        actualizarExistencias(leerExistencias())
        mostrarErrorPizzas = true
        return seleccionPizzasValida()
    }

    internal fun limpiarSeleccion() {
        seleccion.clear()
        categoriaVisible = CategoriaProducto.PIZZA
        mostrarErrorPizzas = false
    }

    fun cantidadDe(producto: Producto): Int = seleccion[producto] ?: 0
}
