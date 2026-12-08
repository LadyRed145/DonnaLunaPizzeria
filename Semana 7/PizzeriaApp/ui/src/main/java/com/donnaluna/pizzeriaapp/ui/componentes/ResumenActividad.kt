package com.donnaluna.pizzeriaapp.ui.componentes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import com.donnaluna.pizzeriaapp.ui.estado.EstadoResumenDonna
import com.donnaluna.pizzeriaapp.ui.estado.ResumenInicio

private const val ENTRADA_CONFIRMACION_MS = 500
private const val PAUSA_CONFIRMACION_MS = 120L

/** Los valores provienen del LiveData observable del ViewModel, no de textos estáticos. */
@Composable
internal fun ResumenActividad(
    resumen: ResumenInicio,
    estado: EstadoResumenDonna,
    idCarga: Long,
    confirmacionPendiente: Boolean,
    activa: Boolean,
    alActualizar: () -> Unit,
    alPresentar: (Long) -> Unit,
    camposRevisados: Int? = null,
    etapasPedido: Int = 0,
    descripcionPedido: String = "Sin pedidos registrados"
) {
    // La consulta real y su confirmación visual son independientes.
    // Un reloj de frames evita que la escala de duración de tween convierta
    // la confirmación en un salto al 100%. No retrasa la publicación de datos.
    val entrada = remember(idCarga) { mutableFloatStateOf(0f) }
    LaunchedEffect(idCarga, estado, confirmacionPendiente, activa) {
        if (activa && estado == EstadoResumenDonna.LISTO && confirmacionPendiente) {
            entrada.floatValue = 0f
            var anterior = withFrameNanos { it }
            var transcurrido = 0L
            val duracion = ENTRADA_CONFIRMACION_MS * 1_000_000L
            while (transcurrido < duracion) {
                val ahora = withFrameNanos { it }
                // Un frame tardío no debe saltarse toda la confirmación.
                transcurrido = (transcurrido + (ahora - anterior).coerceIn(0L, 50_000_000L))
                    .coerceAtMost(duracion)
                anterior = ahora
                entrada.floatValue = transcurrido.toFloat() / duracion.toFloat()
            }
            delay(PAUSA_CONFIRMACION_MS)
            alPresentar(idCarga)
        }
    }
    TarjetaDonna(destacada = true) {
        Text("✦ Resumen de actividad", style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Se actualiza al registrar pedidos desde Entrega.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (estado == EstadoResumenDonna.LISTO && confirmacionPendiente && activa)
                    "Resumen actualizado. Confirmación visual." else estado.mensaje,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = when (estado) {
                    EstadoResumenDonna.ERROR -> MaterialTheme.colorScheme.error
                    EstadoResumenDonna.LISTO -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            TextButton(onClick = alActualizar, enabled = !estado.enCurso) {
                Text(if (estado == EstadoResumenDonna.ERROR) "Reintentar" else "Actualizar")
            }
        }
        // La carga y la confirmación tienen prioridad sobre el avance de la pantalla.
        // Cliente y Panel comparten el mismo indicador; solo cambian etiqueta y valor de reposo.
        val mostrandoConfirmacion = activa && estado == EstadoResumenDonna.LISTO && confirmacionPendiente
        val etiquetaReposo = if (camposRevisados != null) {
            "Datos completados: $camposRevisados de 4"
        } else {
            "Último pedido: $descripcionPedido · $etapasPedido de 4 etapas"
        }
        Text(
            when {
                estado.enCurso -> "Carga del resumen"
                mostrandoConfirmacion -> "Confirmación de actualización"
                else -> etiquetaReposo
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        if (estado.enCurso) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(
                progress = {
                    if (mostrandoConfirmacion) entrada.floatValue else (camposRevisados ?: etapasPedido) / 4f
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        HorizontalDivider()
        FilaEtiquetaValor("Clientes registrados", resumen.totalClientes.toString(), animar = true, destacarEntrada = resumen.totalClientes > 0)
        FilaEtiquetaValor("Pedidos realizados", resumen.totalPedidos.toString(), animar = true, destacarEntrada = resumen.totalPedidos > 0)
        FilaEtiquetaValor("Último cliente registrado", resumen.ultimoCliente ?: "Aún no hay clientes")
    }
}
