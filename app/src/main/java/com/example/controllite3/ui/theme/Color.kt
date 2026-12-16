package com.example.controllite3.ui.theme

import androidx.compose.ui.graphics.Color

// Paleta táctica oscura de alto contraste (HUD).
val HudBackground = Color(0xFF0A0E12)
val HudSurface = Color(0xFF131A22)
val HudSurfaceVariant = Color(0xFF1B2530)
val HudOutline = Color(0xFF2A3A4A)

val HudAccent = Color(0xFF22D3EE)        // Cian: valores y telemetría
val HudAccentDim = Color(0xFF0E7490)
val HudSuccess = Color(0xFF34D399)       // Verde: conectado
val HudWarning = Color(0xFFFBBF24)       // Ámbar: advertencia
val HudDanger = Color(0xFFEF4444)        // Rojo: parada de emergencia
val HudDangerDark = Color(0xFF7F1D1D)

val HudTextPrimary = Color(0xFFE6EDF3)
val HudTextSecondary = Color(0xFF8B9DAF)

// Alias con los nombres originales del proyecto para no romper referencias.
val Purple80 = HudAccent
val PurpleGrey80 = HudTextSecondary
val Pink80 = HudAccent
val Purple40 = HudAccentDim
val PurpleGrey40 = HudTextSecondary
val Pink40 = HudAccent
