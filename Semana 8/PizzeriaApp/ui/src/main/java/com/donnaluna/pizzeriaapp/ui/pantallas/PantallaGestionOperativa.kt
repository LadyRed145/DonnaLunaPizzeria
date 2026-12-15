package com.donnaluna.pizzeriaapp.ui.pantallas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.GestionOperativaViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.PizzeriaViewModelFactory
import modelo.EstadoPedido
import persistencia.JornadaOperativa
import servicios.PedidoSesion
import utils.formatearPesos

/** Pantalla operativa compartida por dos Activities; no mantiene copias de pedidos. */
@Composable
fun PantallaGestionOperativa(operativa: JornadaOperativa, reparto: Boolean, alVolver: () -> Unit, configurarAvisos: (() -> Unit)? = null, estadoWifi: String? = null, compartirPedido: ((PedidoSesion) -> Unit)? = null) {
    val fabrica = remember(operativa) { PizzeriaViewModelFactory(operativa.sesion, operativa = operativa) }
    val gestion: GestionOperativaViewModel = viewModel(factory = fabrica)
    val estado by gestion.estado.collectAsState()
    val pedidos = estado.pedidos.filter { !reparto || it.estado in setOf(
        EstadoPedido.LISTO, EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO) }.sortedByDescending { it.id }

    Scaffold(modifier = Modifier.safeDrawingPadding(), topBar = {
        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = alVolver, enabled = !gestion.guardando) { Text("Volver") }
                Text(if (reparto) "Gestión de reparto" else "Gestión de pedidos",
                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            }
        }
    }) { margenes ->
        Box(Modifier.fillMaxSize().padding(margenes), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 900.dp).fillMaxSize(),
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (reparto) {
                    item(key = "repartidores") {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Repartidores", style = MaterialTheme.typography.titleMedium)
                                estadoWifi?.let {
                                    Text("$it · Pedidos locales", Modifier.testTag("estado-wifi"),
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                configurarAvisos?.let { configurar ->
                                    OutlinedButton(onClick = configurar) { Text("Configurar avisos de entrega") }
                                }
                                estado.repartidores.forEach {
                                    Text("${it.nombre} · ${it.zona} · ${if (it.disponible) "Disponible" else "Ocupado"}")
                                }
                            }
                        }
                    }
                }
                gestion.aviso?.let { mensaje -> item(key = "aviso") {
                    Text(mensaje, color = MaterialTheme.colorScheme.error)
                } }
                if (pedidos.isEmpty()) item(key = "vacio") { Text("No hay pedidos para mostrar.") }
                items(pedidos, key = { it.id }) { pedido ->
                    Card(Modifier.fillMaxWidth().testTag("gestion-pedido-${pedido.id}"),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Pedido #${pedido.id}", style = MaterialTheme.typography.titleMedium)
                            Text("Cliente: ${pedido.cliente}")
                            Text("Estado: ${pedido.estado.descripcion}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("Total: ${formatearPesos(pedido.total)}")
                            if (reparto) Text("Repartidor: ${pedido.repartidor ?: "Sin asignar"}")
                            compartirPedido?.let { compartir ->
                                OutlinedButton(onClick = { compartir(pedido) }, enabled = !gestion.guardando,
                                    modifier = Modifier.testTag("compartir-pedido-${pedido.id}")) { Text("Compartir seguimiento") }
                            }
                            val accion = when {
                                !reparto && pedido.estado == EstadoPedido.EN_PREPARACION -> "Marcar listo"
                                reparto && pedido.estado == EstadoPedido.LISTO -> "Iniciar reparto"
                                reparto && pedido.estado == EstadoPedido.EN_CAMINO -> "Marcar entregado"
                                else -> null
                            }
                            if (accion != null) Button(
                                onClick = { gestion.avanzar(pedido) }, enabled = !gestion.guardando,
                                modifier = Modifier.testTag("gestion-avanzar-${pedido.id}")
                            ) { Text(if (gestion.guardando) "Guardando…" else accion) }
                        }
                    }
                }
            }
        }
    }
}
