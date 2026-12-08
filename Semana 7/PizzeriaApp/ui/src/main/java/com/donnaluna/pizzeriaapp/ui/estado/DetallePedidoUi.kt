package com.donnaluna.pizzeriaapp.ui.estado

import modelo.EstadoPedido
import modelo.Pedido
import utils.desglosarIvaIncluido
import utils.formatearPesos

/** Copia de presentación: nunca expone el Pedido mutable a los Composables. */
internal data class DetallePedidoUi(
    val id: Int,
    val estado: EstadoPedido,
    val cliente: String,
    val productos: List<Pair<String, Int>>,
    val subtotal: String,
    val descuentoVolumen: String,
    val descuentoPromocion: String,
    val neto: String,
    val iva: String,
    val total: String,
    val repartidor: String,
    val puedeAvanzar: Boolean
)

internal fun Pedido.aDetalleUi(): DetallePedidoUi {
    val importes = detalleImportes()
    val iva = desglosarIvaIncluido(importes.total)
    return DetallePedidoUi(id, estado, cliente.nombre,
        cantidadesPorProducto.map { (producto, cantidad) -> producto.nombre to cantidad },
        formatearPesos(importes.subtotal), formatearPesos(importes.descuentoVolumen),
        formatearPesos(importes.descuentoPromocion), formatearPesos(iva.baseNeta),
        formatearPesos(iva.ivaIncluido), formatearPesos(importes.total),
        repartidor?.nombre ?: "Sin asignar",
        estado in listOf(EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO, EstadoPedido.EN_CAMINO))
}
