package com.donnaluna.pizzeriaapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.donnaluna.pizzeriaapp.ui.navegacion.PantallaDonnaLunaPremium
import com.donnaluna.pizzeriaapp.ui.theme.DonnaLunaTheme

/** Entrada Android: aplica el tema y delega la interfaz al módulo :ui. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            DonnaLunaTheme {
                PantallaDonnaLunaPremium()
            }
        }
    }
}
