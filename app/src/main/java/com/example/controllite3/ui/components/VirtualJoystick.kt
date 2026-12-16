package com.example.controllite3.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.controllite3.ui.theme.HudAccent
import com.example.controllite3.ui.theme.HudOutline
import com.example.controllite3.ui.theme.HudSurfaceVariant
import kotlin.math.hypot

/**
 * Joystick virtual táctil.
 *
 * Devuelve valores normalizados en [-1, 1] en los ejes X e Y, con Y hacia arriba
 * positivo (convención del mando).
 *
 * @param onMove se invoca con (x, y) normalizados mientras se arrastra.
 * @param onRelease se invoca al soltar (para centrar y neutralizar el eje).
 */
@Composable
fun VirtualJoystick(
    modifier: Modifier = Modifier,
    size: Dp = 130.dp,
    enabled: Boolean = true,
    onMove: (x: Float, y: Float) -> Unit,
    onRelease: () -> Unit = {},
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val travelPx = remember(size, density) { with(density) { (size / 2).toPx() * 0.82f } }
    val knobRadiusPx = remember(size, density) { with(density) { size.toPx() * 0.18f } }

    Canvas(
        modifier = modifier
            .size(size)
            .pointerInput(enabled, travelPx) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { start ->
                        val center = Offset(this.size.width / 2f, this.size.height / 2f)
                        knobOffset = limitToCircle(start - center, travelPx)
                        onMove(knobOffset.x / travelPx, -knobOffset.y / travelPx)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val center = Offset(this.size.width / 2f, this.size.height / 2f)
                        knobOffset = limitToCircle(change.position - center, travelPx)
                        onMove(knobOffset.x / travelPx, -knobOffset.y / travelPx)
                    },
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onRelease()
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onRelease()
                    },
                )
            },
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val maxRadiusPx = this.size.minDimension / 2f

        // Base del joystick.
        drawCircle(color = HudSurfaceVariant, radius = maxRadiusPx, center = center)
        drawCircle(
            color = if (enabled) HudOutline else HudOutline.copy(alpha = 0.4f),
            radius = maxRadiusPx,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )

        // Cruz guía.
        drawLine(
            color = HudOutline,
            start = Offset(center.x - maxRadiusPx, center.y),
            end = Offset(center.x + maxRadiusPx, center.y),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = HudOutline,
            start = Offset(center.x, center.y - maxRadiusPx),
            end = Offset(center.x, center.y + maxRadiusPx),
            strokeWidth = 1.dp.toPx(),
        )

        // Knob.
        val knobColor = if (enabled) HudAccent else Color.Gray
        drawCircle(color = knobColor, radius = knobRadiusPx, center = center + knobOffset)
    }
}

private fun limitToCircle(offset: Offset, maxRadius: Float): Offset {
    val radius = hypot(offset.x, offset.y)
    if (radius <= maxRadius) return offset
    return Offset(offset.x / radius * maxRadius, offset.y / radius * maxRadius)
}
