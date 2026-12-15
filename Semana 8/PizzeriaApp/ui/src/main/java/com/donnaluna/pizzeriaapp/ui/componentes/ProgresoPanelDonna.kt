package com.donnaluna.pizzeriaapp.ui.componentes

import modelo.EstadoPedido

/** Avance real del último pedido; los rechazos no equivalen a una entrega. */
internal fun etapasPedidoDonna(estado: EstadoPedido?): Int = when (estado) {
    EstadoPedido.EN_PREPARACION -> 1
    EstadoPedido.LISTO -> 2
    EstadoPedido.EN_CAMINO -> 3
    EstadoPedido.ENTREGADO -> 4
    EstadoPedido.RECHAZADO, null -> 0
}

/** Solo una actualización solicitada desde Panel reproduce su confirmación. */
internal fun confirmacionPanelDonna(pendiente: Boolean, idLocal: Long, idCarga: Long): Boolean =
    pendiente && idLocal == idCarga
