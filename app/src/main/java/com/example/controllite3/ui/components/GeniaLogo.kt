package com.example.controllite3.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.controllite3.R

/**
 * Logo oficial de GenIA.
 *
 * Se muestra **directamente** el archivo original (`res/drawable/genia_logo.png`)
 * sin redibujar ni reinterpretar el diseño. Como el HUD es oscuro y el logotipo
 * original es negro/plata sobre fondo claro, se coloca sobre una pequeña placa
 * blanca para conservar su legibilidad y su apariencia original.
 */
@Composable
fun GeniaLogo(
    modifier: Modifier = Modifier,
    height: Dp = 26.dp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Image(
            painter = painterResource(id = R.drawable.genia_logo),
            contentDescription = "GenIA",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(
                width = height * LOGO_ASPECT,
                height = height,
            ),
        )
    }
}

/** Relación de aspecto del logo original (1269x705 px). */
private const val LOGO_ASPECT = 1269f / 705f

