package com.donnaluna.pizzeriaapp.ui.componentes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Capas de color y constelaciones estáticas; el fondo no participa en el fundido. */
@Composable
internal fun FondoEncantadoDonna(modifier: Modifier = Modifier, contenido: @Composable () -> Unit) {
    val oscuro = isSystemInDarkTheme()
    val colores = MaterialTheme.colorScheme
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.linearGradient(listOf(colores.background,
                if (oscuro) Color(0xFF362044) else Color(0xFFF0E5F8), colores.background)))
            val centro = Offset(size.width * .89f, size.height * .12f)
            drawCircle(Brush.radialGradient(listOf(
                if (oscuro) Color(0xFFB56672).copy(alpha = .24f) else Color(0xFFFFD4A4).copy(alpha = .65f),
                Color.Transparent), centro, size.width * .70f), radius = size.width * .70f, center = centro)
            val izquierda = Offset(size.width * .05f, size.height * .62f)
            drawCircle(Brush.radialGradient(listOf(
                if (oscuro) Color(0xFF8E5CC2).copy(alpha = .24f) else Color(0xFFD5B7F7).copy(alpha = .49f),
                Color.Transparent), izquierda, size.width * .66f), radius = size.width * .66f, center = izquierda)
            val luz = if (oscuro) Color(0xFFFFDC91).copy(alpha = .45f) else Color(0xFF99713B).copy(alpha = .35f)
            listOf(.09f to .08f, .91f to .26f, .05f to .43f, .88f to .63f, .11f to .84f, .95f to .92f).forEach { (x,y) ->
                val c = Offset(size.width * x, size.height * y)
                val r = 3.dp.toPx()
                drawLine(luz, c - Offset(r,0f), c + Offset(r,0f), strokeWidth = 1.dp.toPx())
                drawLine(luz, c - Offset(0f,r), c + Offset(0f,r), strokeWidth = 1.dp.toPx())
            }
        }
        contenido()
    }
}
