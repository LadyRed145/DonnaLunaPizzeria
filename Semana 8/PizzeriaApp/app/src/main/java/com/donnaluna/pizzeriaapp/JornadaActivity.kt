package com.donnaluna.pizzeriaapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.donnaluna.pizzeriaapp.ui.theme.DonnaLunaTheme
import kotlinx.coroutines.CancellationException
import persistencia.JornadaOperativa

/** No presenta formularios hasta disponer de la jornada real. */
abstract class JornadaActivity : ComponentActivity() {
    @Composable
    protected abstract fun Contenido(jornada: JornadaOperativa)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as DonnaLunaApplication
        setContent {
            DonnaLunaTheme {
                var jornada by remember { mutableStateOf<JornadaOperativa?>(null) }
                var error by remember { mutableStateOf(false) }
                var intento by remember { mutableIntStateOf(0) }
                LaunchedEffect(intento) {
                    error = false
                    try { jornada = app.obtenerJornada() }
                    catch (cancelada: CancellationException) { throw cancelada }
                    catch (_: Exception) { error = true }
                }
                val actual = jornada
                if (actual != null) {
                    Contenido(actual)
                } else {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            if (error) {
                                Text("No se pudo recuperar la jornada. Los datos guardados se conservan.")
                                Button(onClick = { intento++ }) { Text("Reintentar") }
                            } else {
                                CircularProgressIndicator()
                                Text("Recuperando jornada…")
                            }
                        }
                    }
                }
            }
        }
    }
}
