package com.donnaluna.pizzeriaapp.ui.navegacion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Descriptor de presentación de un destino, separado de las reglas de navegación. */
private data class DestinoMenuDonna(val pagina: Int, val titulo: String, val icono: String)

private val destinosDonna = listOf(
    DestinoMenuDonna(6, "Inicio", "🏠"),
    DestinoMenuDonna(0, "Clientes", "👤"),
    DestinoMenuDonna(1, "Pizzas y productos", "🍕"),
    DestinoMenuDonna(2, "Pedidos y entrega", "🛵"),
    DestinoMenuDonna(3, "Panel de gestión", "📊")
)

/** Único menú de navegación global. Delega las validaciones en el ViewModel. */
@Composable
internal fun MenuNavegacionDonna(
    paginaActual: Int,
    onNavegar: (Int) -> Unit,
    mostrarPedidos: Boolean = false,
    mostrarReparto: Boolean = false
) {
    var expandido by remember { mutableStateOf(false) }
    val colorIcono = Color.White
    val descripcion = if (expandido) "Cerrar menú de navegación" else "Abrir menú de navegación"

    Box {
        IconButton(
            onClick = { expandido = !expandido },
            modifier = Modifier.semantics { contentDescription = descripcion }
        ) {
            Canvas(Modifier.size(24.dp)) {
                val grosor = 2.dp.toPx()
                val margen = 3.dp.toPx()
                val centro = size.height / 2f
                val separacion = 6.dp.toPx()
                for (fila in -1..1) {
                    val y = centro + fila * separacion
                    drawLine(
                        color = colorIcono,
                        start = Offset(margen, y),
                        end = Offset(size.width - margen, y),
                        strokeWidth = grosor,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expandido,
            onDismissRequest = { expandido = false },
            modifier = Modifier.widthIn(min = 208.dp)
        ) {
            val destinos = destinosDonna + listOfNotNull(
                DestinoMenuDonna(4, "Gestionar pedidos", "📋").takeIf { mostrarPedidos },
                DestinoMenuDonna(5, "Gestionar reparto", "🛵").takeIf { mostrarReparto }
            )
            destinos.forEach { item ->
                val activa = paginaActual == item.pagina
                DropdownMenuItem(
                    text = {
                        Text(
                            text = item.titulo,
                            fontWeight = if (activa) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (activa) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        expandido = false
                        onNavegar(item.pagina)
                    },
                    modifier = Modifier.semantics { selected = activa },
                    leadingIcon = {
                        Text(
                            text = item.icono,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.clearAndSetSemantics {}
                        )
                    },
                    trailingIcon = if (activa) {
                        {
                            Text(
                                text = "✓",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    } else null
                )
            }
        }
    }
}
