package com.donnaluna.pizzeriaapp.ui.pantallas

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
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
import com.donnaluna.pizzeriaapp.ui.animaciones.MensajeConfirmacionDonna
import com.donnaluna.pizzeriaapp.ui.componentes.EstadoVisualPedido
import com.donnaluna.pizzeriaapp.ui.componentes.FilaEtiquetaValor
import com.donnaluna.pizzeriaapp.ui.componentes.ItemInventario
import com.donnaluna.pizzeriaapp.ui.componentes.MensajeDonna
import com.donnaluna.pizzeriaapp.ui.componentes.ResumenActividad
import com.donnaluna.pizzeriaapp.ui.componentes.ResumenJornada
import com.donnaluna.pizzeriaapp.ui.componentes.TarjetaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.TituloBloque
import com.donnaluna.pizzeriaapp.ui.componentes.confirmacionPanelDonna
import com.donnaluna.pizzeriaapp.ui.componentes.etapasPedidoDonna
import com.donnaluna.pizzeriaapp.ui.estado.ResumenInicio
import com.donnaluna.pizzeriaapp.ui.viewmodel.MainViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.RegistroViewModel
import modelo.EstadoPedido

/** Consulta del último pedido, jornada e inventario, sin duplicar la lógica de negocio. */
@Composable
internal fun PantallaPanel(vm: MainViewModel, registro: RegistroViewModel, resumen: ResumenInicio, avanzarEstado: () -> Unit) {
    val estadoUltimoPedido = registro.pedidoVisible?.estado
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
    PestanasPanelDonna(vm, registro, avanzarEstado)
}

/** El resumen y su confirmación permanecen montados al cambiar de pestaña. */
@Composable
private fun PestanasPanelDonna(vm: MainViewModel, registro: RegistroViewModel, avanzarEstado: () -> Unit) {
    val vista = vm.panelVista
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        listOf("Pedido", "Jornada", "Stock").forEachIndexed { indice, titulo ->
            FilterChip(selected = vista == indice, onClick = { vm.seleccionarPanel(indice) }, label = { Text(titulo) })
        }
    }
    key(vista) {
        ContenidoPanelDonna(vm, registro, avanzarEstado, vista)
    }
}

/** Renderiza la pestaña activa con datos ya preparados por los ViewModels. */
@Composable
private fun ContenidoPanelDonna(vm: MainViewModel, registro: RegistroViewModel, avanzarEstado: () -> Unit, vista: Int) {
    when (vista) {
        0 -> {
            val pedido = registro.pedidoVisible
            if (registro.confirmacionPedidoVisible) {
                MensajeConfirmacionDonna(registro.aviso)
            } else {
                MensajeDonna(registro.aviso)
            }
            if (pedido == null) {
                TarjetaDonna {
                    Text("Todavía no hay pedidos registrados.")
                    Text("Crea uno desde Clientes, Pizzas y productos, y Pedidos y entrega en el menú superior.", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                TarjetaDonna(destacada = true) {
                    Text("Pedido #${pedido.id}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    EstadoVisualPedido(pedido.estado)
                    Text("Cliente: ${pedido.cliente}")
                    HorizontalDivider()
                    pedido.productos.forEach { (producto, cantidad) ->
                        FilaEtiquetaValor(producto, "x$cantidad")
                    }
                    HorizontalDivider()
                    FilaEtiquetaValor("Subtotal", pedido.subtotal)
                    FilaEtiquetaValor("Descuento por volumen", "−${pedido.descuentoVolumen}")
                    FilaEtiquetaValor("Descuento promocional", "−${pedido.descuentoPromocion}")
                    FilaEtiquetaValor("Neto", pedido.neto)
                    FilaEtiquetaValor("IVA incluido", pedido.iva)
                    HorizontalDivider()
                    Text(
                        if (pedido.estado == EstadoPedido.RECHAZADO) "TOTAL REFERENCIAL (SIN COBRO)" else "TOTAL FINAL",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        pedido.total,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("Repartidor: ${pedido.repartidor}")
                    if (pedido.puedeAvanzar) {
                        Button(onClick = avanzarEstado, enabled = !registro.guardando, modifier = Modifier.fillMaxWidth()) {
                            Text(if (registro.guardando) "Guardando estado…" else "Avanzar estado del pedido")
                        }
                    }
                }
            }
        }
        1 -> {
            TarjetaDonna(destacada = true) {
                Text("Reporte del día", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val panel = vm.panel
                ResumenJornada(
                    pedidos = panel.pedidos,
                    completados = panel.completados,
                    pendientes = panel.pendientes,
                    rechazados = panel.rechazados
                )
                HorizontalDivider()
                if (panel.filas.isEmpty()) Text("Aún no hay pedidos en esta jornada.")
                panel.filas.forEach { fila -> Text(fila) }
            }
        }
        else -> {
            TarjetaDonna(destacada = true) {
                Text("Inventario disponible", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Stock inicial: ${vm.panel.stockInicial} porciones por ingrediente",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                val existencias = vm.panel.existencias
                existencias.forEach { (ingrediente, unidades) ->
                    ItemInventario(ingrediente, unidades, vm.panel.stockInicial)
                }
            }
        }
    }
}
