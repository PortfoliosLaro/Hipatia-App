package com.uncamporojo.hipatia.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

enum class ThemeMode(val label: String) {
    SYSTEM("Seguir al sistema"),
    LIGHT_PAPYRUS("Papiro Antiguo (Claro)"),
    DARK_LIBRARY("Biblioteca Nocturna (Oscuro)")
}

private val DarkColorScheme = darkColorScheme(
    primary = CaramelDarkPrimary,
    onPrimary = OnCaramelDarkPrimary,
    primaryContainer = CaramelDarkContainer,
    onPrimaryContainer = OnCaramelDarkContainer,
    secondary = SepiaDarkSecondary,
    onSecondary = OnSepiaDarkSecondary,
    secondaryContainer = SepiaDarkContainer,
    onSecondaryContainer = OnSepiaDarkContainer,
    tertiary = AmberDarkTertiary,
    onTertiary = OnAmberDarkTertiary,
    tertiaryContainer = AmberDarkContainer,
    onTertiaryContainer = OnAmberDarkContainer,
    background = DarkLeatherBackground,
    onBackground = ParchmentTextDark,
    surface = DarkLeatherSurface,
    onSurface = ParchmentTextDark,
    surfaceVariant = DarkLeatherSurfaceVariant,
    onSurfaceVariant = ParchmentTextSecondaryDark,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = WaxSealErrorDark,
    onError = OnWaxSealErrorDark,
    errorContainer = WaxSealErrorContainerDark,
    onErrorContainer = OnWaxSealErrorContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = CaramelPrimary,
    onPrimary = OnCaramelPrimary,
    primaryContainer = CaramelContainer,
    onPrimaryContainer = OnCaramelContainer,
    secondary = SepiaSecondary,
    onSecondary = OnSepiaSecondary,
    secondaryContainer = SepiaContainer,
    onSecondaryContainer = OnSepiaContainer,
    tertiary = AmberTertiary,
    onTertiary = OnAmberTertiary,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = PapyrusBackground,
    onBackground = InkTextPrimary,
    surface = PapyrusSurface,
    onSurface = InkTextPrimary,
    surfaceVariant = PapyrusSurfaceVariant,
    onSurfaceVariant = InkTextSecondary,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineVariant,
    error = WaxSealError,
    onError = OnWaxSealError,
    errorContainer = WaxSealErrorContainer,
    onErrorContainer = OnWaxSealErrorContainer
)

@Composable
fun HipatiaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    darkTheme: Boolean = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT_PAPYRUS -> false
        ThemeMode.DARK_LIBRARY -> true
    },
    // Desactivado por defecto para preservar la identidad Papiro y Caramelo en Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = HipatiaShapes,
        content = content
    )
}
