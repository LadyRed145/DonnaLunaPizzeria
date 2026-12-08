package com.donnaluna.pizzeriaapp.ui.estado

/** Datos de jornada e inventario preparados para su representación. */
internal data class PanelUi(
    val pedidos: Int,
    val pendientes: Int,
    val completados: Int,
    val rechazados: Int,
    val filas: List<String>,
    val stockInicial: Int,
    val existencias: Map<String, Long>
)
