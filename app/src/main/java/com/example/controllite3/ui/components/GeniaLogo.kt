package com.example.controllite3.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.controllite3.R

/**
 * Logo oficial de GenIA, integrado sobre el HUD oscuro **sin fondo blanco**.
 *
 * Se usa la imagen original (`genia_logo_light.png`): es el mismo archivo
 * `genia_logo.png` con la luminancia invertida y el alfa preservado, de modo que
 * la tipografía negra del original se lee sobre el fondo oscuro y no queda
 * ninguna caja blanca pegada al HUD. El diseño no se redibuja ni se reinterpreta.
 */
@Composable
fun GeniaLogo(
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
) {
    Image(
        painter = painterResource(id = R.drawable.genia_logo_light),
        contentDescription = "GenIA",
        contentScale = ContentScale.Fit,
        modifier = modifier.size(
            width = height * LOGO_ASPECT,
            height = height,
        ),
    )
}

/** Relación de aspecto del logo original (1269x705 px). */
private const val LOGO_ASPECT = 1269f / 705f
