package com.donnaluna.pizzeriaapp.ui.animaciones

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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

private const val DURACION_TRANSICION_MS = 300
private val ORDEN_PANTALLAS = listOf(6, 0, 1, 2, 3)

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
    var paginaAnterior by remember { mutableIntStateOf(pagina) }
    var direccionAnterior by remember { mutableIntStateOf(1) }
    val direccion = if (pagina == paginaAnterior) direccionAnterior else
        if (ORDEN_PANTALLAS.indexOf(pagina) > ORDEN_PANTALLAS.indexOf(paginaAnterior)) 1 else -1

    val focusManager = LocalFocusManager.current
    val desplazamiento = with(LocalDensity.current) {
        12.dp.roundToPx()
    }

    val entrada = remember(desplazamiento, direccion) {
        fadeIn(
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = LinearEasing
            )
        ) + slideInHorizontally(
            initialOffsetX = { direccion * desplazamiento },
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = FastOutSlowInEasing
            )
        )
    }
    val salida = remember(desplazamiento, direccion) {
        fadeOut(
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = LinearEasing
            )
        ) + slideOutHorizontally(
            targetOffsetX = { -direccion * desplazamiento / 2 },
            animationSpec = tween(
                durationMillis = DURACION_TRANSICION_MS,
                easing = FastOutSlowInEasing
            )
        )
    }

    LaunchedEffect(pagina) {
        if (paginaAnterior != pagina) {
            focusManager.clearFocus(force = true)
            direccionAnterior = direccion
            paginaAnterior = pagina
        }
    }

    Box(
        modifier = modifier.clipToBounds()
    ) {
        ORDEN_PANTALLAS.forEach { destino ->
            key(destino) {
                val activa = pagina == destino

                AnimatedVisibility(
                    visible = activa,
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
                            .then(proteccion)
                    ) {
                        contenido(destino)
                    }
                }
            }
        }
    }
}
