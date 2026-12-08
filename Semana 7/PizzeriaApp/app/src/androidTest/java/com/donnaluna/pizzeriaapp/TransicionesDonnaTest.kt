package com.donnaluna.pizzeriaapp

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.donnaluna.pizzeriaapp.ui.animaciones.EscenarioTransicionDonnaPrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** Verifica el render real del componente de producción con el reloj virtual de Compose. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TransicionesDonnaTest {
    @get:Rule
    val compose = createComposeRule()

    private val pagina = mutableIntStateOf(0)

    private fun preparar(inicial: Int) {
        pagina.intValue = inicial
        compose.mainClock.autoAdvance = true
        compose.setContent { EscenarioTransicionDonnaPrueba(pagina.intValue) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun centro(): Color {
        val imagen = compose.onNodeWithTag("transicion-donna-prueba").captureToImage()
        return imagen.toPixelMap()[imagen.width / 2, imagen.height / 2]
    }

    private fun cambiar(destino: Int) {
        compose.runOnIdle { pagina.intValue = destino }
    }

    private fun canal(color: Color, destino: Int): Float = when (destino) {
        0 -> color.blue
        1 -> color.red
        2 -> color.green
        else -> error("El análisis de canales requiere un color primario.")
    }

    private fun afirmarColor(esperado: Color, actual: Color) {
        assertEquals("Rojo", esperado.red, actual.red, 0.04f)
        assertEquals("Verde", esperado.green, actual.green, 0.04f)
        assertEquals("Azul", esperado.blue, actual.blue, 0.04f)
    }

    private fun afirmarSoloDestino(destino: Int) {
        compose.onNodeWithTag("destino-$destino").assertExists()
        (0..3).filter { it != destino }.forEach {
            compose.onNodeWithTag("destino-$it").assertDoesNotExist()
        }
    }

    private fun verificarFundido(origen: Int, destino: Int, colorOrigen: Color, colorDestino: Color) {
        preparar(origen)
        try {
            // Inicio: la página anterior está completamente visible.
            afirmarColor(colorOrigen, centro())
            afirmarSoloDestino(origen)
            cambiar(destino)
            var intermedio = false
            var comienzoGradual = false
            // Se muestrean frames, no se espera tiempo real ni se realizan clicks/scroll.
            // Hay margen para el frame inicial de recomposición de AnimatedVisibility.
            repeat(12) {
                compose.mainClock.advanceTimeByFrame()
                val pixel = centro()
                val entrada = canal(pixel, destino)
                val salida = canal(pixel, origen)
                if (entrada < 0.35f && salida > 0.40f) comienzoGradual = true
                if (entrada in 0.40f..0.60f) {
                    // La capa entrante se dibuja encima de la saliente. Sobre negro:
                    // canal entrante = a; canal saliente = (1-a) * (1-a).
                    // Si no hubiera fadeOut, el segundo canal sería (1-a).
                    val esperadoSalida = (1f - entrada) * (1f - entrada)
                    assertTrue("FadeOut incorrecto: entrada=$entrada salida=$salida",
                        salida > 0.04f && abs(salida - esperadoSalida) < 0.12f)
                    assertTrue("La pantalla saliente sigue demasiado opaca",
                        salida < (1f - entrada) - 0.10f)
                    intermedio = true
                }
            }
            assertTrue("No se observó el comienzo gradual", comienzoGradual)
            assertTrue("No se observó un frame intermedio de FadeIn/FadeOut", intermedio)
            compose.mainClock.advanceTimeBy(320L)
            afirmarColor(colorDestino, centro())
            afirmarSoloDestino(destino)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun fade_in_y_fade_out_al_avanzar() {
        verificarFundido(0, 1, Color.Blue, Color.Red)
    }

    @Test
    fun fade_in_y_fade_out_al_regresar() {
        verificarFundido(1, 0, Color.Red, Color.Blue)
    }

    @Test
    fun cambios_rapidos_conservan_solo_el_ultimo_destino() {
        preparar(0)
        try {
            cambiar(1)
            compose.mainClock.advanceTimeBy(48L)
            cambiar(2)
            compose.mainClock.advanceTimeBy(48L)
            cambiar(3)
            compose.mainClock.advanceTimeBy(48L)
            // Regreso antes de finalizar la transición previa.
            cambiar(0)
            compose.mainClock.advanceTimeBy(480L)
            afirmarColor(Color.Blue, centro())
            afirmarSoloDestino(0)
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }
}
