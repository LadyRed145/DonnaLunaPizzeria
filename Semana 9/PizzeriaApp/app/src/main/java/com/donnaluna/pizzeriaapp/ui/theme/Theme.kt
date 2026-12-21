package com.donnaluna.pizzeriaapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Paleta de Compose seleccionada según el tema del sistema. */
@Composable
fun DonnaLunaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) {
            DonnaLunaDarkColors
        } else {
            DonnaLunaLightColors
        },
        content = content
    )
}
