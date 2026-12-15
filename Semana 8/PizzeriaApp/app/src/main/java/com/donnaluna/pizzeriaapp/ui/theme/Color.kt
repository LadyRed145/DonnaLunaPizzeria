package com.donnaluna.pizzeriaapp.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Paletas Material 3: marca, fondos/superficies, contornos y errores.
// Se mantienen los pares color/onColor para legibilidad.
internal val DonnaLunaDarkColors = darkColorScheme(
    primary = Color(0xFFD5B7F7),
    onPrimary = Color(0xFF352047),

    primaryContainer = Color(0xFF8D63B3),
    onPrimaryContainer = Color(0xFFF9F4FF),

    secondary = Color(0xFFFFBC8B),
    onSecondary = Color(0xFF492B17),

    secondaryContainer = Color(0xFF5C4377),
    onSecondaryContainer = Color(0xFFF1E2FF),

    tertiary = Color(0xFFFFDC91),
    onTertiary = Color(0xFF44300D),

    tertiaryContainer = Color(0xFF594321),
    onTertiaryContainer = Color(0xFFFFE8B5),

    background = Color(0xFF21192D),
    onBackground = Color(0xFFFFF3FF),

    surface = Color(0xFF30243E),
    onSurface = Color(0xFFFFF3FF),

    surfaceVariant = Color(0xFF493754),
    onSurfaceVariant = Color(0xFFDFD0EC),

    surfaceContainerLowest = Color(0xFF1C1426),
    surfaceContainerLow = Color(0xFF2A2037),
    surfaceContainer = Color(0xFF352741),
    surfaceContainerHigh = Color(0xFF3A2B48),
    surfaceContainerHighest = Color(0xFF493754),

    outline = Color(0xFFA18BB8),
    outlineVariant = Color(0xFF765C8C),

    error = Color(0xFFFFA39D),
    onError = Color(0xFF561B1B),
    errorContainer = Color(0xFF633138),
    onErrorContainer = Color(0xFFFFDAD6)
)

// La variante clara conserva la misma organización de roles.
internal val DonnaLunaLightColors = lightColorScheme(
    primary = Color(0xFF6D4593),
    onPrimary = Color.White,

    primaryContainer = Color(0xFFF0E5F8),
    onPrimaryContainer = Color(0xFF2F1742),

    secondary = Color(0xFFE8A46C),
    onSecondary = Color(0xFF4B250A),

    secondaryContainer = Color(0xFFFFE2C9),
    onSecondaryContainer = Color(0xFF4B250A),

    tertiary = Color(0xFFF9D56E),
    onTertiary = Color(0xFF4A3900),

    tertiaryContainer = Color(0xFFFFEBA9),
    onTertiaryContainer = Color(0xFF4A3900),

    background = Color(0xFFF8F3FA),
    onBackground = Color(0xFF261D2D),

    surface = Color(0xFFFFFCFF),
    onSurface = Color(0xFF261D2D),

    surfaceVariant = Color(0xFFF0E8F5),
    onSurfaceVariant = Color(0xFF6D6177),

    outline = Color(0xFFC9B9D6),
    outlineVariant = Color(0xFFE5D9EE),

    error = Color(0xFFC93C32),
    onError = Color.White
)
