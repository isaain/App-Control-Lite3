package com.example.controllite3.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.controllite3.domain.GaitMode
import com.example.controllite3.domain.RobotUiState
import com.example.controllite3.ui.components.GeniaLogo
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
 * Layout for the 1334x750 landscape panel:
 * ```
 * ┌──────────────────────────────────────────────────────────────────────┐
 * │ [GenIA]   ● CONNECTED    GAIT   STATE   BATTERY   NETWORK   [E-STOP] │
 * ├──────────────────────────────────────────────────────────────────────┤
 * │ Forward Velocity    [-]  [+1.00]  [+]  [SET]                         │
 * │ Lateral Velocity    [-]  [+0.00]  [+]  [SET]                         │
 * │ Angular Velocity    [-]  [+0.00]  [+]  [SET]                         │
 * │ Pan Angle           [-]  [+0.00]  [+]  [SET]                         │
 * │ Tilt Angle          [-]  [+0.00]  [+]  [SET]                         │
 * ├──────────────────────────────────────────────────────────────────────┤
 * │ [STAND]  [SIT]                                        GAIT MODE      │
 * │ GAIT chips (scrollable)                                              │
 * └──────────────────────────────────────────────────────────────────────┘
 * ```
 */
@Composable
fun RobotControlScreen(
    state: RobotUiState,
    onConnect: (String, Int, Int, Int) -> Unit,
    onDisconnect: () -> Unit,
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
            onConnect = onConnect,
            onDisconnect = onDisconnect,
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
    onConnect: (String, Int, Int, Int) -> Unit,
    onDisconnect: () -> Unit,
    onEmergencyStop: () -> Unit,
    onClearEmergency: () -> Unit,
) {
    var showConfig by remember { mutableStateOf(false) }
    var ip by remember { mutableStateOf(state.connection.robotIp) }
    var commandPort by remember { mutableStateOf(state.connection.commandPort.toString()) }
    var localPort by remember { mutableStateOf(state.connection.localPort.toString()) }
    var telemetryPort by remember { mutableStateOf(state.connection.telemetryPort.toString()) }
    // Error de validación local del panel de red (se muestra en el HUD).
    var configError by remember { mutableStateOf<String?>(null) }

    Column {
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
            GeniaLogo(height = 44.dp)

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

            Spacer(Modifier.weight(1f))

            OutlinedButton(
                onClick = { showConfig = !showConfig },
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text("NETWORK", style = HudLabelStyle.copy(fontSize = 12.sp), color = HudAccent)
            }

            Spacer(Modifier.width(8.dp))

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

        if (showConfig) {
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(HudSurface)
                    .border(1.dp, HudOutline, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NetworkField("Robot IP", ip, Modifier.weight(1.4f)) { ip = it }
                    NetworkField("Cmd Port", commandPort, Modifier.weight(0.9f)) { commandPort = it }
                    NetworkField("Local Port", localPort, Modifier.weight(0.9f)) { localPort = it }
                    NetworkField("Telem. Port", telemetryPort, Modifier.weight(0.9f)) { telemetryPort = it }

                    Button(
                        onClick = {
                            // Parseo seguro: nunca NumberFormatException, nunca cierre de app.
                            // Si algo no es un puerto válido se muestra en el HUD.
                            val cmd = parsePort(commandPort)
                            val local = parsePort(localPort)
                            val tele = parsePort(telemetryPort)
                            when {
                                ip.isBlank() ->
                                    configError = "Robot IP vacía"

                                cmd == null ->
                                    configError = "Cmd Port inválido (1..65535)"

                                local == null ->
                                    configError = "Local Port inválido (1..65535)"

                                tele == null ->
                                    configError = "Telem. Port inválido (1..65535)"

                                else -> {
                                    configError = null
                                    onConnect(ip, cmd, local, tele)
                                }
                            }
                        },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HudAccent,
                            contentColor = HudBackground,
                        ),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Text(
                            "CONNECT",
                            style = HudLabelStyle.copy(fontSize = 12.sp),
                            color = HudBackground,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            configError = null
                            onDisconnect()
                        },
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Text(
                            "DISCONNECT",
                            style = HudLabelStyle.copy(fontSize = 12.sp),
                            color = HudTextSecondary,
                        )
                    }
                }

                // Mensaje de error del panel (validación local) y/o del cliente UDP.
                val message = configError ?: state.connection.lastError
                if (message != null) {
                    Text(
                        text = message,
                        style = HudLabelStyle.copy(fontSize = 12.sp),
                        color = HudDanger,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun NetworkField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, style = HudLabelStyle) },
        singleLine = true,
        maxLines = 1,
        // Color explícito de alto contraste: el valor (IP / puerto) debe leerse
        // siempre sobre el fondo oscuro del HUD.
        textStyle = MonoValueStyle.copy(fontSize = 15.sp, color = VALUE_TEXT_COLOR),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = VALUE_TEXT_COLOR,
            unfocusedTextColor = VALUE_TEXT_COLOR,
            disabledTextColor = VALUE_TEXT_COLOR,
            focusedBorderColor = HudAccent,
            unfocusedBorderColor = HudOutline,
            cursorColor = HudAccent,
        ),
        modifier = modifier,
    )
}

// -------------------------------------------------------------------------
// Control panel: 5 parameters with - / + / numeric input / SET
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
        ParameterRow(
            label = "Forward Velocity",
            unit = "m/s",
            value = state.velocity.forward,
            modifier = Modifier.weight(1f),
            onValue = { onVelocity(it, state.velocity.lateral, state.velocity.angular) },
        )
        ParameterRow(
            label = "Lateral Velocity",
            unit = "m/s",
            value = state.velocity.lateral,
            modifier = Modifier.weight(1f),
            onValue = { onVelocity(state.velocity.forward, it, state.velocity.angular) },
        )
        ParameterRow(
            label = "Angular Velocity",
            unit = "rad/s",
            value = state.velocity.angular,
            modifier = Modifier.weight(1f),
            onValue = { onVelocity(state.velocity.forward, state.velocity.lateral, it) },
        )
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

        StepButton("-") {
            error = null
            onValue((value - VALUE_STEP).coerceIn(VALUE_RANGE.start, VALUE_RANGE.endInclusive))
        }

        Spacer(Modifier.width(8.dp))

        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                error = null
            },
            singleLine = true,
            maxLines = 1,
            isError = error != null,
            // Color de texto explícito de alto contraste: en la pantalla de 4.7"
            // el campo quedaba con el color por defecto y el valor no se leía.
            textStyle = MonoValueStyle.copy(
                fontSize = 18.sp,
                color = VALUE_TEXT_COLOR,
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = VALUE_TEXT_COLOR,
                unfocusedTextColor = VALUE_TEXT_COLOR,
                disabledTextColor = VALUE_TEXT_COLOR,
                focusedBorderColor = HudAccent,
                unfocusedBorderColor = HudOutline,
                cursorColor = HudAccent,
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { applyText() }),
            // Ancho mínimo garantizado: el padding interno de OutlinedTextField
            // (16dp x 2) recortaba "+0.00" cuando el campo era demasiado estrecho.
            modifier = Modifier.widthIn(min = VALUE_FIELD_MIN_WIDTH),
        )

        Spacer(Modifier.width(8.dp))

        StepButton("+") {
            error = null
            onValue((value + VALUE_STEP).coerceIn(VALUE_RANGE.start, VALUE_RANGE.endInclusive))
        }

        Spacer(Modifier.width(8.dp))

        OutlinedButton(
            onClick = { applyText() },
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.height(56.dp),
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

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = HudAccent,
        modifier = Modifier.size(56.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = HudBackground,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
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
 * Ancho mínimo del campo numérico.
 *
 * `OutlinedTextField` añade 16dp de padding interno a cada lado, así que un
 * campo de 76dp sólo deja ~44dp útiles: justo para "+0.00" en monoespaciada a
 * 18sp. Por debajo de eso el valor se recorta y parece vacío.
 */
private val VALUE_FIELD_MIN_WIDTH = 92.dp

/** Color explícito de alto contraste para los valores numéricos y los botones. */
private val VALUE_TEXT_COLOR = Color.White

/** Rango válido de cualquier puerto UDP. */
private val PORT_RANGE = 1..65535

/**
 * Parsea un puerto escrito en el panel de red.
 *
 * Devuelve null si no es un número o si está fuera de `1..65535`, de modo que el
 * llamador pueda mostrar un error en el HUD en lugar de lanzar
 * `NumberFormatException` (uno de los crashes originales al pulsar CONNECT).
 */
private fun parsePort(raw: String): Int? =
    raw.trim().toIntOrNull()?.takeIf { it in PORT_RANGE }

private fun formatValue(value: Float): String = String.format(Locale.US, "%+.2f", value)
