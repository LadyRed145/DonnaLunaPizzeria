package com.donnaluna.pizzeriaapp.ui.estado

/** Estados observables de la carga real del resumen. */
internal enum class EstadoResumenDonna(val mensaje: String, val enCurso: Boolean = false) {
    PENDIENTE("Resumen pendiente de carga."),
    CARGANDO("Cargando datos de clientes y pedidos…", true),
    GENERANDO("Generando resumen del pedido…", true),
    ACTUALIZANDO("Actualizando resumen de actividad…", true),
    LISTO("Resumen actualizado."),
    ERROR("No se pudo cargar el resumen. Puedes reintentar.")
}
