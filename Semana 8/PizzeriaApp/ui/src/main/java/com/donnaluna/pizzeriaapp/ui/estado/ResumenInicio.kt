package com.donnaluna.pizzeriaapp.ui.estado

/** Estado reactivo de la sesión; el modelo y la lógica permanecen en :datos y :utilidades. */
data class ResumenInicio(val totalClientes: Int, val totalPedidos: Int, val ultimoCliente: String?)
