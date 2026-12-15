package com.donnaluna.pizzeriaapp.ui.animaciones

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

private val coloresPrueba = listOf(Color.Blue, Color.Red, Color.Green, Color.White)

/** Escenario exclusivo de debug: utiliza exactamente la transición de producción. */
@Composable
fun EscenarioTransicionDonnaPrueba(pagina: Int) {
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("transicion-donna-prueba")) {
        TransicionPantallaDonna(pagina, Modifier.fillMaxSize()) { destino ->
            Box(Modifier.fillMaxSize().background(coloresPrueba[destino]).testTag("destino-$destino"))
        }
    }
}
