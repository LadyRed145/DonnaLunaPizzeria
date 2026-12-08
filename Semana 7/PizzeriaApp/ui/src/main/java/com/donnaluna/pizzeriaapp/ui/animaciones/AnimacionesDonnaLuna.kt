package com.donnaluna.pizzeriaapp.ui.animaciones

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

private const val DURACION_TRANSICION_MS = 140
private const val TOTAL_PANTALLAS = 4

/**
 * Coordina las transiciones simultaneas de entrada y salida.
 * Conserva el estado y las reglas de navegacion del ViewModel.
 */
@Composable
internal fun TransicionPantallaDonna(
    pagina: Int,
    modifier: Modifier = Modifier,
    contenido: @Composable (Int) -> Unit
) {
    var iniciada by remember { mutableStateOf(false) }
    var paginaAnterior by remember { mutableIntStateOf(pagina) }

    val focusManager = LocalFocusManager.current
    val desplazamiento = with(LocalDensity.current) {
        8.dp.roundToPx()
    }

    val entrada = remember(desplazamiento) {
        fadeIn(
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = LinearEasing
            )
        ) + slideInVertically(
            initialOffsetY = { desplazamiento },
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = FastOutSlowInEasing
            )
        )
    }
    val salida = remember(desplazamiento) {
        fadeOut(
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = LinearEasing
            )
        ) + slideOutVertically(
            targetOffsetY = { -desplazamiento / 2 },
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = FastOutSlowInEasing
            )
        )
    }

    LaunchedEffect(Unit) {
        iniciada = true
    }

    LaunchedEffect(pagina) {
        if (paginaAnterior != pagina) {
            focusManager.clearFocus(force = true)
            paginaAnterior = pagina
        }
    }

    Box(
        modifier = modifier.clipToBounds()
    ) {
        repeat(TOTAL_PANTALLAS) { destino ->
            key(destino) {
                val activa = pagina == destino

                AnimatedVisibility(
                    visible = iniciada && activa,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (activa) 1f else 0f),
                    enter = entrada,
                    exit = salida,
                    label = "TransicionDonnaLuna"
                ) {
                    val proteccion = if (!activa) {
                        Modifier
                            .clearAndSetSemantics {}
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(
                                            PointerEventPass.Initial
                                        ).changes.forEach {
                                            it.consume()
                                        }
                                    }
                                }
                            }
                    } else {
                        Modifier
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                MaterialTheme.colorScheme.background
                            )
                            .then(proteccion)
                    ) {
                        contenido(destino)
                    }
                }
            }
        }
    }
}
