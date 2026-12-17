package com.example.controllite3.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.controllite3.domain.BodyOrientation
import com.example.controllite3.domain.GaitMode
import com.example.controllite3.domain.RobotUiState
import com.example.controllite3.domain.VelocityCommand
import com.example.controllite3.ui.components.GeniaLogo
import com.example.controllite3.ui.theme.ControlLite3Theme
import com.example.controllite3.ui.theme.HudAccent
import com.example.controllite3.ui.theme.HudBackground
import com.example.controllite3.ui.theme.HudDanger
import com.example.controllite3.ui.theme.HudLabelStyle
import com.example.controllite3.ui.theme.HudOutline
import com.example.controllite3.ui.theme.HudSuccess
import com.example.controllite3.ui.theme.HudSurface
import com.example.controllite3.ui.theme.HudSurfaceVariant
import com.example.controllite3.ui.theme.HudTextPrimary
import com.example.controllite3.ui.theme.HudTextSecondary
import com.example.controllite3.ui.theme.HudWarning
import com.example.controllite3.ui.theme.MonoValueStyle
import java.util.Locale

/**
 * Main tactical HUD screen.
 *
 * La conexión con el Lite3 es **fija y automática** (IP `192.168.2.1`, Cmd 43893,
 * Local 43893, Telem. 43897). Por eso la barra superior no tiene ningún control de
 * red: ni botón `NETWORK`, ni campos de IP/puertos, ni `CONNECT` / `DISCONNECT`.
 *
 * Layout for the 1334x750 landscape panel:
 * ```
 * ┌──────────────────────────────────────────────────────────────────────┐
 * │ [GenIA]   ● CONNECTED    GAIT   STATE   BATTERY          [E-STOP]    │
 * ├──────────────────────────────────────────────────────────────────────┤
 * │ VELOCITY                                                             │
 * │ Forward Velocity      Lateral Velocity     Angular Velocity  [SET]  │
 * │ [-] [+1.00] [+]       [-] [+0.00] [+]       [-] [+0.00] [+]  [ZERO]  │
 * │ Pan Angle           [-]  [+0.00]  [+]  [SET]                         │
 * │ Tilt Angle          [-]  [+0.00]  [+]  [SET]                         │
 * ├──────────────────────────────────────────────────────────────────────┤
 * │ [STAND]  [SIT]                                        GAIT MODE      │
 * │ GAIT chips (scrollable)                                              │
 * └──────────────────────────────────────────────────────────────────────┘
 * ```
 *
 * Los 3 ejes de velocidad comparten **un único `SET`** (que llama a
 * `setVelocity(vel_f, vel_l, vel_a)`) y un `ZERO` que los pone a cero de golpe.
 */
@Composable
fun RobotControlScreen(
    state: RobotUiState,
    onVelocity: (Float, Float, Float) -> Unit,
    onOrientation: (Float, Float) -> Unit,
    onStandUp: () -> Unit,
    onSitDown: () -> Unit,
    onGaitSelected: (Int) -> Unit,
    onEmergencyStop: () -> Unit,
    onClearEmergency: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HudBackground)
            .padding(8.dp),
    ) {
        TopBar(
            state = state,
            onEmergencyStop = onEmergencyStop,
            onClearEmergency = onClearEmergency,
        )

        Spacer(Modifier.height(8.dp))

        // The five numeric parameters: - / numeric input / + / SET.
        ControlPanel(
            state = state,
            onVelocity = onVelocity,
            onOrientation = onOrientation,
            modifier = Modifier.fillMaxWidth().weight(1f),
        )

        Spacer(Modifier.height(8.dp))

        ActionPanel(
            state = state,
            onStandUp = onStandUp,
            onSitDown = onSitDown,
            onGaitSelected = onGaitSelected,
        )
    }
}

// -------------------------------------------------------------------------
// Top bar
// -------------------------------------------------------------------------

@Composable
private fun TopBar(
    state: RobotUiState,
    onEmergencyStop: () -> Unit,
    onClearEmergency: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(HudSurface)
            .border(1.dp, HudOutline, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // GenIA logo, integrated on the dark HUD (no white plate).
        GeniaLogo(height = 48.dp)

        Spacer(Modifier.width(16.dp))

        val connected = state.connection.connected
        StatusDot(color = if (connected) HudSuccess else HudDanger)
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (connected) "CONNECTED" else "DISCONNECTED",
            style = HudLabelStyle.copy(fontSize = 12.sp),
            color = if (connected) HudSuccess else HudDanger,
        )

        Spacer(Modifier.width(22.dp))
        Column {
            Text("GAIT", style = HudLabelStyle.copy(fontSize = 11.sp), color = HudTextSecondary)
            Text(
                text = state.gaitMode.label,
                style = MonoValueStyle.copy(fontSize = 16.sp),
                color = HudAccent,
            )
        }

        Spacer(Modifier.width(22.dp))
        Column {
            Text("STATE", style = HudLabelStyle.copy(fontSize = 11.sp), color = HudTextSecondary)
            Text(
                text = state.status.label.uppercase(Locale.US),
                style = MonoValueStyle.copy(fontSize = 16.sp),
                color = HudTextPrimary,
            )
        }

        Spacer(Modifier.width(22.dp))
        Column {
            Text("BATTERY", style = HudLabelStyle.copy(fontSize = 11.sp), color = HudTextSecondary)
            Text(
                text = "${state.telemetry.batteryLevel.toInt()} %",
                style = MonoValueStyle.copy(fontSize = 16.sp),
                color = when {
                    state.telemetry.batteryLevel < 15f -> HudDanger
                    state.telemetry.batteryLevel < 30f -> HudWarning
                    else -> HudSuccess
                },
            )
        }

        // Sin botón NETWORK: la IP y los puertos son fijos y la conexión es
        // automática, así que aquí solo queda el estado y el E-STOP.
        Spacer(Modifier.weight(1f))

        // Emergency stop, always visible.
        Button(
            onClick = onEmergencyStop,
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = HudDanger,
                contentColor = Color.White,
            ),
            modifier = Modifier.height(52.dp),
        ) {
            Text(
                text = "E-STOP",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                letterSpacing = 1.sp,
            )
        }

        if (state.emergencyStopped) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onClearEmergency,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text(
                    "RE-ARM",
                    style = HudLabelStyle.copy(fontSize = 12.sp),
                    color = HudWarning,
                )
            }
        }
    }
}

// -------------------------------------------------------------------------
// Control panel: velocity block + orientation parameters
// -------------------------------------------------------------------------

@Composable
private fun ControlPanel(
    state: RobotUiState,
    onVelocity: (Float, Float, Float) -> Unit,
    onOrientation: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(HudSurface)
            .border(1.dp, HudOutline, RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Los 3 campos de velocidad van juntos en un bloque compacto con un
        // único SET que envía (vel_f, vel_l, vel_a) de una sola vez, más un
        // ZERO / STOP VEL que los pone a cero inmediatamente.
        // El bloque de velocidad tiene altura fija porque debe contener 3 filas
        // de ejes + los botones SET/ZERO. Pan y Tilt se reparten el resto.
        VelocityBlock(
            state = state,
            onVelocity = onVelocity,
            modifier = Modifier.fillMaxWidth().height(VELOCITY_BLOCK_HEIGHT),
        )

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ParameterRow(
                label = "Pan Angle",
                unit = "°",
                value = state.orientation.pan,
                modifier = Modifier.weight(1f),
                onValue = { onOrientation(it, state.orientation.tilt) },
            )
            ParameterRow(
                label = "Tilt Angle",
                unit = "°",
                value = state.orientation.tilt,
                modifier = Modifier.weight(1f),
                onValue = { onOrientation(state.orientation.pan, it) },
            )
        }
    }
}

/**
 * Bloque de los 3 campos de velocidad (`vel_f`, `vel_l`, `vel_a`).
 *
 * Reemplaza a los tres `SET` individuales: aquí hay **un solo `SET`** que toma
 * los tres valores visibles y llama a
 * [RobotController.setVelocity][com.example.controllite3.domain.RobotController.setVelocity]
 * con exactamente los 3 parámetros, y un `ZERO / STOP VEL` que los pone a cero.
 *
 * Los borradores de texto se mantienen en estado local para que editar un campo
 * no dispare envíos al robot: el robot solo recibe cuando se pulsa `SET`, `ZERO`
 * o cuando el gamepad mueve los sticks.
 */
@Composable
private fun VelocityBlock(
    state: RobotUiState,
    onVelocity: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Drafts editables de los 3 ejes (texto tal cual lo escribe el usuario).
    var forwardText by remember { mutableStateOf(formatValue(state.velocity.forward)) }
    var lateralText by remember { mutableStateOf(formatValue(state.velocity.lateral)) }
    var angularText by remember { mutableStateOf(formatValue(state.velocity.angular)) }
    var error by remember { mutableStateOf<String?>(null) }

    // Si el valor cambia desde fuera (gamepad, ZERO, emergencyStop) y el usuario
    // no está a medio editar, el campo se sincroniza con el estado real.
    SyncDraft(forwardText, state.velocity.forward, error) { forwardText = it }
    SyncDraft(lateralText, state.velocity.lateral, error) { lateralText = it }
    SyncDraft(angularText, state.velocity.angular, error) { angularText = it }

    /** Valida el rango de un eje y devuelve el valor o null si es inválido. */
    fun parseAxis(raw: String): Float? {
        val parsed = raw.replace(',', '.').trim().toFloatOrNull() ?: return null
        return parsed.takeIf { it >= VALUE_RANGE.start && it <= VALUE_RANGE.endInclusive }
    }

    /**
     * Aplica los 3 valores editados con **una sola** llamada a `setVelocity`.
     * Si algún campo es inválido no se envía nada y se muestra el error en el HUD.
     */
    fun applyAll() {
        val f = parseAxis(forwardText)
        val l = parseAxis(lateralText)
        val a = parseAxis(angularText)
        when {
            f == null -> error = "Forward Velocity: invalid number or out of range"
            l == null -> error = "Lateral Velocity: invalid number or out of range"
            a == null -> error = "Angular Velocity: invalid number or out of range"
            else -> {
                error = null
                // Única llamada con los 3 parámetros.
                onVelocity(f, l, a)
                forwardText = formatValue(f)
                lateralText = formatValue(l)
                angularText = formatValue(a)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(HudSurfaceVariant)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // El error de validación solo aparece si hay uno: no reserva altura fija,
        // así los 3 ejes tienen todo el espacio vertical del bloque.
        if (error != null) {
            Text(
                text = error.orEmpty(),
                style = HudLabelStyle.copy(fontSize = 11.sp),
                color = HudDanger,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // A la izquierda: los 3 ejes apilados en filas compactas.
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                VelocityRow(
                    label = "Forward Velocity",
                    unit = "m/s",
                    text = forwardText,
                    onTextChange = {
                        forwardText = it
                        error = null
                    },
                    onDone = { applyAll() },
                    isError = error != null,
                    modifier = Modifier.weight(1f),
                    onStep = { delta ->
                        error = null
                        val next = (state.velocity.forward + delta)
                            .coerceIn(VALUE_RANGE.start, VALUE_RANGE.endInclusive)
                        forwardText = formatValue(next)
                        onVelocity(next, state.velocity.lateral, state.velocity.angular)
                    },
                )
                VelocityRow(
                    label = "Lateral Velocity",
                    unit = "m/s",
                    text = lateralText,
                    onTextChange = {
                        lateralText = it
                        error = null
                    },
                    onDone = { applyAll() },
                    isError = error != null,
                    modifier = Modifier.weight(1f),
                    onStep = { delta ->
                        error = null
                        val next = (state.velocity.lateral + delta)
                            .coerceIn(VALUE_RANGE.start, VALUE_RANGE.endInclusive)
                        lateralText = formatValue(next)
                        onVelocity(state.velocity.forward, next, state.velocity.angular)
                    },
                )
                VelocityRow(
                    label = "Angular Velocity",
                    unit = "rad/s",
                    text = angularText,
                    onTextChange = {
                        angularText = it
                        error = null
                    },
                    onDone = { applyAll() },
                    isError = error != null,
                    modifier = Modifier.weight(1f),
                    onStep = { delta ->
                        error = null
                        val next = (state.velocity.angular + delta)
                            .coerceIn(VALUE_RANGE.start, VALUE_RANGE.endInclusive)
                        angularText = formatValue(next)
                        onVelocity(state.velocity.forward, state.velocity.lateral, next)
                    },
                )
            }

            // A la derecha: un solo SET para los 3 ejes y el ZERO / STOP VEL.
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(BUTTON_COLUMN_WIDTH).fillMaxHeight(),
            ) {
                Button(
                    onClick = { applyAll() },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HudAccent,
                        contentColor = HudBackground,
                    ),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    Text(
                        text = "SET",
                        style = HudLabelStyle.copy(fontSize = 14.sp, letterSpacing = 1.sp),
                        color = HudBackground,
                        maxLines = 1,
                    )
                }

                OutlinedButton(
                    onClick = {
                        // Corta el avance inmediatamente: los 3 ejes a cero.
                        error = null
                        onVelocity(0f, 0f, 0f)
                        forwardText = formatValue(0f)
                        lateralText = formatValue(0f)
                        angularText = formatValue(0f)
                    },
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    Text(
                        text = "ZERO",
                        style = HudLabelStyle.copy(fontSize = 13.sp, letterSpacing = 1.sp),
                        color = HudWarning,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Sincroniza el borrador de texto con el valor real cuando éste cambia desde
 * fuera (gamepad, ZERO, E-STOP). Se hace fuera de la composición para no
 * mutar estado durante el cálculo del frame.
 */
@Composable
private fun SyncDraft(
    text: String,
    value: Float,
    error: String?,
    onSync: (String) -> Unit,
) {
    LaunchedEffect(text, value, error) {
        val parsed = text.replace(',', '.').trim().toFloatOrNull()
        if (error == null && parsed != value) {
            onSync(formatValue(value))
        }
    }
}

/**
 * Un eje de velocidad en una fila compacta:
 * etiqueta + unidad | `-` | campo numérico | `+`
 *
 * La fila ocupa todo el ancho disponible, así la etiqueta ("Forward Velocity")
 * nunca se recorta y el valor en grande se lee en la pantalla de 4.7".
 */
@Composable
private fun VelocityRow(
    label: String,
    unit: String,
    text: String,
    onTextChange: (String) -> Unit,
    onDone: () -> Unit,
    isError: Boolean,
    modifier: Modifier = Modifier,
    onStep: (Float) -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(HudSurface)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Etiqueta + unidad a la izquierda, con el espacio que sobre.
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = label,
                style = HudLabelStyle.copy(fontSize = 14.sp, letterSpacing = 0.4.sp),
                color = HudTextPrimary,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = unit,
                style = HudLabelStyle.copy(fontSize = 11.sp),
                color = HudTextSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }

        StepButton("-", size = 26.dp, fontSize = 16.sp) { onStep(-VALUE_STEP) }

        Spacer(Modifier.width(4.dp))

        ValueField(
            value = text,
            onValueChange = onTextChange,
            isError = isError,
            onDone = onDone,
            width = VALUE_FIELD_WIDTH,
            height = 26.dp,
        )

        Spacer(Modifier.width(4.dp))

        StepButton("+", size = 26.dp, fontSize = 16.sp) { onStep(VALUE_STEP) }
    }
}

/**
 * Single parameter adjuster: `-` button, numeric input, `+` button and a `SET`
 * confirmation that validates the range before applying the value.
 */
@Composable
private fun ParameterRow(
    label: String,
    unit: String,
    value: Float,
    modifier: Modifier = Modifier,
    onValue: (Float) -> Unit,
) {
    var text by remember { mutableStateOf(formatValue(value)) }
    var error by remember { mutableStateOf<String?>(null) }

    // Keep the text box in sync while the value changes from the gamepad.
    val formatted = formatValue(value)
    if (error == null && (text.toFloatOrNull() != value)) {
        text = formatted
    }

    fun applyText() {
        val parsed = text.replace(',', '.').trim().toFloatOrNull()
        when {
            parsed == null -> error = "Invalid number"
            parsed < VALUE_RANGE.start || parsed > VALUE_RANGE.endInclusive ->
                error = "Range ${formatValue(VALUE_RANGE.start)} … ${formatValue(VALUE_RANGE.endInclusive)}"

            else -> {
                error = null
                onValue(parsed)
                text = formatValue(parsed)
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(HudSurfaceVariant)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = HudLabelStyle.copy(fontSize = 15.sp, letterSpacing = 0.6.sp),
                color = HudTextPrimary,
                maxLines = 1,
            )
            Text(
                text = unit,
                style = HudLabelStyle.copy(fontSize = 11.sp),
                color = HudTextSecondary,
            )
        }

        StepButton("-", size = 40.dp, fontSize = 22.sp) {
            error = null
            onValue((value - VALUE_STEP).coerceIn(VALUE_RANGE.start, VALUE_RANGE.endInclusive))
        }

        Spacer(Modifier.width(8.dp))

        ValueField(
            value = text,
            onValueChange = {
                text = it
                error = null
            },
            isError = error != null,
            onDone = { applyText() },
        )

        Spacer(Modifier.width(8.dp))

        StepButton("+", size = 40.dp, fontSize = 22.sp) {
            error = null
            onValue((value + VALUE_STEP).coerceIn(VALUE_RANGE.start, VALUE_RANGE.endInclusive))
        }

        Spacer(Modifier.width(8.dp))

        OutlinedButton(
            onClick = { applyText() },
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.height(44.dp),
        ) {
            Text(
                "SET",
                style = HudLabelStyle.copy(fontSize = 14.sp, letterSpacing = 1.sp),
                color = HudAccent,
            )
        }

        if (error != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = error.orEmpty(),
                style = HudLabelStyle.copy(fontSize = 12.sp),
                color = HudDanger,
                maxLines = 1,
            )
        }
    }
}

/**
 * Campo numérico compacto para los 5 parámetros del panel de control.
 *
 * Se usa [BasicTextField] (sin padding interno ni label flotante) en lugar de
 * `OutlinedTextField`: éste último reserva 16dp a cada lado más la zona del
 * label, y en la pantalla de 4.7" de la Retroid Pocket 4 el valor "+0.00"
 * quedaba recortado y parecía una casilla vacía.
 *
 * El ancho es fijo ([VALUE_FIELD_WIDTH]) y el texto se centra con color
 * explícito de alto contraste, así que el valor siempre se ve.
 */
@Composable
private fun ValueField(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    onDone: () -> Unit,
    width: Dp = VALUE_FIELD_WIDTH,
    height: Dp = 36.dp,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MonoValueStyle.copy(
            fontSize = 18.sp,
            color = VALUE_TEXT_COLOR,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(HudAccent),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .width(width)
            .height(height),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(FIELD_BACKGROUND)
                    .border(
                        width = 1.dp,
                        color = if (isError) HudDanger else HudOutline,
                        shape = RoundedCornerShape(6.dp),
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                innerTextField()
            }
        },
    )
}

@Composable
private fun StepButton(
    label: String,
    size: Dp = 56.dp,
    fontSize: TextUnit = 28.sp,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = HudAccent,
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = HudBackground,
                fontWeight = FontWeight.ExtraBold,
                fontSize = fontSize,
            )
        }
    }
}

// -------------------------------------------------------------------------
// Actions and gait selector
// -------------------------------------------------------------------------

@Composable
private fun ActionPanel(
    state: RobotUiState,
    onStandUp: () -> Unit,
    onSitDown: () -> Unit,
    onGaitSelected: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(HudSurface)
            .border(1.dp, HudOutline, RoundedCornerShape(8.dp))
            .padding(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Los botones de acción toman el ancho disponible; el chip de GAIT MODE
            // no usa weight para que nunca se comprima ni se recorte en 1334x750.
            ActionButton(
                label = "STAND",
                color = HudSuccess,
                onClick = onStandUp,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "SIT",
                color = HudWarning,
                onClick = onSitDown,
                modifier = Modifier.weight(1f),
            )

            Spacer(Modifier.weight(0.4f))

            Text(
                text = "GAIT MODE",
                style = HudLabelStyle.copy(fontSize = 12.sp),
                color = HudTextSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            // contentPadding final: el último chip no queda pegado ni recortado
            // contra el borde derecho del panel en pantallas de 4.7".
            contentPadding = PaddingValues(start = 2.dp, end = 2.dp),
        ) {
            items(GaitMode.entries) { gait ->
                val selected = gait == state.gaitMode
                Surface(
                    onClick = { onGaitSelected(gait.id) },
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) HudAccent else HudSurfaceVariant,
                ) {
                    Text(
                        text = gait.label,
                        style = HudLabelStyle.copy(fontSize = 13.sp, letterSpacing = 0.6.sp),
                        color = if (selected) HudBackground else HudTextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------------------
// Reusable pieces
// -------------------------------------------------------------------------

@Composable
private fun StatusDot(color: Color) {
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(RoundedCornerShape(50))
            .background(color),
    )
}

@Composable
private fun ActionButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = HudSurfaceVariant,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = HudLabelStyle.copy(fontSize = 17.sp, letterSpacing = 1.sp),
                color = color,
            )
        }
    }
}

// -------------------------------------------------------------------------
// Value helpers
// -------------------------------------------------------------------------

/** Normalized range shared by every parameter (values are scaled per axis). */
private val VALUE_RANGE = -1f..1f

/** Button step size for the `-` / `+` controls. */
private const val VALUE_STEP = 0.1f

/**
 * Ancho fijo del campo numérico (fila de Pan / Tilt Angle).
 *
 * Con [BasicTextField] no hay padding interno de 16dp x 2 ni label flotante que
 * robe sitio, así que 78dp son espacio útil real: suficiente para "+0.00" en
 * monoespaciada a 18sp sin que el valor quede recortado.
 */
private val VALUE_FIELD_WIDTH = 78.dp

/**
 * Ancho de la columna con los botones `SET` y `ZERO` del bloque de velocidad.
 *
 * 84dp es ancho suficiente para "SET"/"ZERO" a 13-14sp y deja el resto del panel
 * para los 3 ejes en la pantalla de 4.7".
 */
private val BUTTON_COLUMN_WIDTH = 84.dp

/**
 * Altura del bloque de los 3 ejes de velocidad.
 *
 * Tres filas de eje (~30dp cada una) más el `spacedBy` interno y el padding
 * vertical: ~118dp. Se fija en 120dp para que las 3 filas quepan siempre y
 * `SET`/`ZERO` tengan sitio, dejando el resto del panel para Pan y Tilt.
 */
private val VELOCITY_BLOCK_HEIGHT = 110.dp

/** Fondo propio del campo, ligeramente más oscuro que la fila que lo contiene. */
private val FIELD_BACKGROUND = Color(0xFF0E161E)

/** Color explícito de alto contraste para los valores numéricos y los botones. */
private val VALUE_TEXT_COLOR = Color.White

private fun formatValue(value: Float): String = String.format(Locale.US, "%+.2f", value)

// -------------------------------------------------------------------------
// Previews (solo para verificar el layout en la pantalla de 4.7")
// -------------------------------------------------------------------------

@Preview(name = "Lite3 HUD 1334x750", widthDp = 667, heightDp = 375, showBackground = true)
@Composable
private fun RobotControlScreenPreview() {
    ControlLite3Theme {
        RobotControlScreen(
            state = RobotUiState(
                velocity = VelocityCommand(forward = 0.4f, lateral = -0.2f, angular = 0.1f),
                orientation = BodyOrientation(pan = 0.3f, tilt = -0.1f),
            ),
            onVelocity = { _, _, _ -> },
            onOrientation = { _, _ -> },
            onStandUp = {},
            onSitDown = {},
            onGaitSelected = {},
            onEmergencyStop = {},
            onClearEmergency = {},
        )
    }
}
