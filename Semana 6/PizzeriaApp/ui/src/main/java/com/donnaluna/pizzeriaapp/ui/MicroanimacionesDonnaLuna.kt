package com.donnaluna.pizzeriaapp.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val DURACION_NUMERO_MS = 160
private const val DURACION_TARJETA_MS = 220
private const val INTERVALO_TARJETAS_MS = 45
private const val DURACION_SEGMENTO_MS = 260
private const val DURACION_DESTELLO_MS = 950
private const val PAUSA_LUNAR_MS = 2600

/** Decoración lunar: conserva los colores del tema y las dimensiones de la cabecera. */
@Composable
internal fun EmblemaLunarDonna() {
    val brillo = remember { Animatable(0.55f) }
    // Alterna destellos y pausas: durante la pausa no solicita frames de animación.
    LaunchedEffect(brillo) {
        while (true) {
            brillo.animateTo(1f, tween(DURACION_DESTELLO_MS, easing = FastOutSlowInEasing))
            brillo.animateTo(0.55f, tween(DURACION_DESTELLO_MS, easing = FastOutSlowInEasing))
            delay(PAUSA_LUNAR_MS.toLong())
        }
    }
    val estilo = MaterialTheme.typography.titleMedium
    val color = MaterialTheme.colorScheme.tertiary
    Row(
        modifier = Modifier.clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("✦", modifier = Modifier.graphicsLayer { alpha = brillo.value }, color = color,
            style = estilo, fontWeight = FontWeight.Bold)
        Text("☾", modifier = Modifier.graphicsLayer {
            translationY = (brillo.value - 0.775f) * 6.dp.toPx()
            rotationZ = (brillo.value - 0.775f) * 16f
        }, color = color, style = estilo, fontWeight = FontWeight.Bold)
        Text("✦", modifier = Modifier.graphicsLayer { alpha = 1.55f - brillo.value }, color = color,
            style = estilo, fontWeight = FontWeight.Bold)
    }
}

/** Entrada escalonada sin expandir, desplazar ni bloquear el layout de las tarjetas. */
@Composable
internal fun EntradaTarjetaDonna(indice: Int, contenido: @Composable () -> Unit) {
    // LazyColumn conserva este estado por clave al reciclar tarjetas.
    var entradaTerminada by rememberSaveable { mutableStateOf(false) }
    val entrada = remember { Animatable(if (entradaTerminada) 1f else 0f) }
    LaunchedEffect(indice) {
        if (!entradaTerminada) {
            entrada.animateTo(1f, tween(DURACION_TARJETA_MS,
                delayMillis = indice.coerceIn(0, 4) * INTERVALO_TARJETAS_MS,
                easing = FastOutSlowInEasing))
            entradaTerminada = true
        }
    }
    Box(modifier = Modifier.fillMaxWidth().graphicsLayer {
        val avance = entrada.value
        alpha = 0.40f + 0.60f * avance
        translationY = (1f - avance) * 18.dp.toPx()
        scaleX = 0.97f + 0.03f * avance
        scaleY = scaleX
    }) { contenido() }
}

/** Anima únicamente los valores que cambian; nunca inventa un valor intermedio. */
@Composable
internal fun NumeroAnimadoDonna(
    valor: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight = FontWeight.SemiBold,
    textAlign: TextAlign = TextAlign.Center,
    destacarEntrada: Boolean = false
) {
    val escala = remember { Animatable(if (destacarEntrada) 0.88f else 1f) }
    if (destacarEntrada) {
        LaunchedEffect(escala) {
            if (escala.value < 1f) {
                escala.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
        }
    }
    AnimatedContent(
        targetState = valor,
        modifier = modifier.graphicsLayer { scaleX = escala.value; scaleY = escala.value },
        contentAlignment = if (textAlign == TextAlign.End) Alignment.CenterEnd else Alignment.Center,
        transitionSpec = {
            (fadeIn(tween(DURACION_NUMERO_MS)) + slideInVertically(tween(DURACION_NUMERO_MS)) { it / 3 }) togetherWith
                (fadeOut(tween(DURACION_NUMERO_MS)) + slideOutVertically(tween(DURACION_NUMERO_MS)) { -it / 3 })
        },
        label = "NumeroDonna"
    ) { numero ->
        Text(numero, style = style, fontWeight = fontWeight, textAlign = textAlign)
    }
}

/** Sello visual para una confirmación que ya ocurrió correctamente. */
@Composable
internal fun MensajeConfirmacionDonna(texto: String) {
    val escala = remember { Animatable(0.65f) }
    LaunchedEffect(Unit) {
        escala.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(38.dp).graphicsLayer {
                scaleX = escala.value; scaleY = escala.value
            }.background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center
        ) {
            Text("✓", color = MaterialTheme.colorScheme.onTertiaryContainer,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Box(modifier = Modifier.weight(1f)) { MensajeDonna(texto) }
    }
}

/** La barra refleja exclusivamente los estados alcanzados del pedido. */
@Composable
internal fun SegmentoPedidoDonna(alcanzado: Boolean) {
    val progreso by animateFloatAsState(
        targetValue = if (alcanzado) 1f else 0f,
        animationSpec = tween(DURACION_SEGMENTO_MS, easing = FastOutSlowInEasing),
        label = "SegmentoPedidoDonna"
    )
    val fondo = MaterialTheme.colorScheme.surfaceVariant
    val relleno = MaterialTheme.colorScheme.primary
    // El progreso cambia solo el dibujo, no las medidas de la fila.
    Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
        val radio = size.height / 2f
        drawRoundRect(color = fondo, cornerRadius = CornerRadius(radio))
        val ancho = size.width * progreso.coerceIn(0f, 1f)
        if (ancho > 0f) {
            val radioRelleno = minOf(radio, ancho / 2f)
            drawRoundRect(
                color = relleno,
                size = Size(ancho, size.height),
                cornerRadius = CornerRadius(radioRelleno, radio)
            )
        }
    }
}
