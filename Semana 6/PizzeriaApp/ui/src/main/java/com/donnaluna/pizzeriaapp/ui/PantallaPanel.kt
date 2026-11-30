package com.donnaluna.pizzeriaapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import modelo.EstadoPedido
import utils.desglosarIvaIncluido
import utils.formatearPesos

/** Consulta del último pedido, jornada e inventario, sin duplicar la lógica de negocio. */
@Composable
internal fun PantallaPanel(vm: PizzeriaViewModel, resumen: ResumenInicio, revision: Int) {
    // Pedido es mutable: revision invalida la lectura al cambiar su estado.
    val estadoUltimoPedido = remember(vm.ultimoPedido, revision) { vm.ultimoPedido?.estado }
    val etapasPedido = etapasPedidoDonna(estadoUltimoPedido)
    // Una confirmación de otra pantalla no debe reiniciar el avance del pedido.
    // Solo las actualizaciones solicitadas aquí reproducen el recorrido visual.
    val idActualizacionPanel = remember { mutableLongStateOf(-1L) }
    val activa = vm.pagina == 3
    val idCarga = vm.idCargaResumen
    val pendiente = vm.confirmacionResumenPendiente
    val confirmacionLocal = confirmacionPanelDonna(pendiente, idActualizacionPanel.longValue, idCarga)
    LaunchedEffect(activa, idCarga, pendiente, confirmacionLocal) {
        if (activa && pendiente && !confirmacionLocal) {
            vm.marcarResumenPresentado(idCarga)
        }
    }
    ResumenActividad(
        resumen = resumen,
        estado = vm.estadoResumen,
        idCarga = idCarga,
        confirmacionPendiente = confirmacionLocal,
        activa = activa,
        alActualizar = {
            val anterior = vm.idCargaResumen
            vm.actualizarResumen()
            val actual = vm.idCargaResumen
            if (actual != anterior) idActualizacionPanel.longValue = actual
        },
        alPresentar = vm::marcarResumenPresentado,
        etapasPedido = etapasPedido,
        descripcionPedido = estadoUltimoPedido?.descripcion ?: "Sin pedidos registrados"
    )
    TituloBloque(
        etiqueta = "PANEL DE CONTROL",
        titulo = "Seguimiento y gestión",
        descripcion = "Consulta el pedido, la jornada y el inventario."
    )
    PestanasPanelDonna(vm, revision)
}

/** El resumen y su confirmación permanecen montados al cambiar de pestaña. */
@Composable
private fun PestanasPanelDonna(vm: PizzeriaViewModel, revision: Int) {
    val vista = vm.panelVista
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf("Pedido", "Jornada", "Stock").forEachIndexed { indice, titulo ->
            FilterChip(selected = vista == indice, onClick = { vm.panelVista = indice }, label = { Text(titulo) })
        }
    }
    key(vista) {
        ContenidoPanelDonna(vm, revision, vista)
    }
}

@Composable
private fun ContenidoPanelDonna(vm: PizzeriaViewModel, revision: Int, vista: Int) {
    when (vista) {
        0 -> {
            val pedido = vm.ultimoPedido
            if (pedido != null && pedido.estado != EstadoPedido.RECHAZADO &&
                vm.aviso.startsWith("Pedido #${pedido.id} confirmado.")) {
                MensajeConfirmacionDonna(vm.aviso)
            } else {
                MensajeDonna(vm.aviso)
            }
            if (pedido == null) {
                TarjetaDonna {
                    Text("Todavía no hay pedidos registrados.")
                    Text("Crea uno desde Clientes, Pizzas y productos, y Pedidos y entrega en el menú superior.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                TarjetaDonna(destacada = true) {
                    Text("Pedido #${pedido.id}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    // El objeto Pedido es mutable; revision señala sus cambios reales.
                    val estadoActual = remember(pedido, revision) { pedido.estado }
                    EstadoVisualPedido(estadoActual)
                    Text("Cliente: ${pedido.cliente.nombre}")
                    HorizontalDivider()
                    pedido.cantidadesPorProducto.forEach { (producto, cantidad) ->
                        FilaEtiquetaValor(producto.nombre, "x$cantidad")
                    }
                    val importes = remember(pedido, revision) { pedido.detalleImportes() }
                    HorizontalDivider()
                    FilaEtiquetaValor("Subtotal", formatearPesos(importes.subtotal))
                    FilaEtiquetaValor("Descuento por volumen", "−${formatearPesos(importes.descuentoVolumen)}")
                    FilaEtiquetaValor("Descuento promocional", "−${formatearPesos(importes.descuentoPromocion)}")
                    val iva = remember(importes.total) { desglosarIvaIncluido(importes.total) }
                    FilaEtiquetaValor("Neto", formatearPesos(iva.baseNeta))
                    FilaEtiquetaValor("IVA incluido", formatearPesos(iva.ivaIncluido))
                    HorizontalDivider()
                    Text(
                        if (pedido.estado == EstadoPedido.RECHAZADO) "TOTAL REFERENCIAL (SIN COBRO)" else "TOTAL FINAL",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        formatearPesos(importes.total),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("Repartidor: ${pedido.repartidor?.nombre ?: "Sin asignar"}")
                    if (pedido.estado in listOf(EstadoPedido.EN_PREPARACION, EstadoPedido.LISTO, EstadoPedido.EN_CAMINO)) {
                        Button(onClick = { vm.avanzarEstado() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Avanzar estado del pedido")
                        }
                    }
                }
            }
        }
        1 -> {
            TarjetaDonna(destacada = true) {
                Text("Reporte del día", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val pendientes = remember(vm, revision) { vm.jornada.pendientes() }
                val completados = remember(vm, revision) { vm.jornada.completados() }
                val rechazados = remember(vm, revision) { vm.jornada.rechazados() }
                ResumenJornada(
                    pedidos = vm.jornada.cantidadRegistrada(),
                    completados = completados.size,
                    pendientes = pendientes.size,
                    rechazados = rechazados.size
                )
                HorizontalDivider()
                val pedidos = remember(vm, revision) {
                    pendientes + completados + rechazados
                }
                if (pedidos.isEmpty()) Text("Aún no hay pedidos en esta jornada.")
                pedidos.forEach { pedido ->
                    Text("#${pedido.id} · ${pedido.cliente.nombre} · ${pedido.estado.descripcion}")
                }
            }
        }
        else -> {
            TarjetaDonna(destacada = true) {
                Text("Inventario disponible", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Stock inicial: ${vm.inventario.stockInicial} porciones por ingrediente",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                val existencias = remember(vm, revision) { vm.inventario.consultarExistencias() }
                existencias.forEach { (ingrediente, unidades) ->
                    ItemInventario(ingrediente, unidades, vm.inventario.stockInicial)
                }
            }
        }
    }
}
