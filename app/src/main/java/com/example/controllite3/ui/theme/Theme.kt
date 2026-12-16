package com.example.controllite3.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val HudColorScheme = darkColorScheme(
    primary = HudAccent,
    onPrimary = HudBackground,
    secondary = HudAccentDim,
    onSecondary = HudTextPrimary,
    tertiary = HudSuccess,
    onTertiary = HudBackground,
    background = HudBackground,
    onBackground = HudTextPrimary,
    surface = HudSurface,
    onSurface = HudTextPrimary,
    surfaceVariant = HudSurfaceVariant,
    onSurfaceVariant = HudTextSecondary,
    outline = HudOutline,
    error = HudDanger,
    onError = HudTextPrimary,
)

/**
 * Tema único oscuro (HUD táctico). No usamos color dinámico: el contraste es
 * parte funcional de la interfaz de control.
 */
@Composable
fun ControlLite3Theme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HudColorScheme,
        typography = HudTypography,
        content = content,
    )
}
