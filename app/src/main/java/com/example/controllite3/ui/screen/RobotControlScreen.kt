package com.example.controllite3.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.controllite3.domain.ConnectionState
import com.example.controllite3.domain.DriveMode
import com.example.controllite3.domain.GaitMode
import com.example.controllite3.domain.RobotUiState
import com.example.controllite3.protocol.Lite3Protocol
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
 * ┌───────────────────────────────────────────────────────────────────────┐
 * │ [GenIA]  ● CONNECTED 192.168.1.120  GAIT  STATE  BATTERY  NETWORK E-STOP │
 * ├───────────────────────────────────────────────────────────────────────┤
 * │ Forward Velocity   [-] [+1.00] [+]  Set     range / unit notes        │
 * │ Lateral Velocity   [-] [+0.00] [+]  Set                              │
 * │ Angular Velocity   [-] [+0.00] [+]  Set                              │
 * │ Pan Angle          [-] [+0.00] [+]  Set                              │
 * │ Tilt Angle         [-] [+0.00] [+]  Set                              │
 * ├───────────────────────────────────────────────────────────────────────┤
 * │ [STAND] [SIT] [SAVE / STOP]      ◀ L1  GAIT MODE  R1 ▶                 │
 * │ GAIT chips (scrollable)                                               │
 * │ MODE [Move Mode] [Complex]                        rpy telemetry        │
 * └───────────────────────────────────────────────────────────────────────┘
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
    onGaitNext: () -> Unit,
    onGaitPrevious: () -> Unit,
    onDriveMode: (DriveMode) -> Unit,
    onEmergencyStop: () -> Unit,
    onClearEmergency: () -> Unit,
    onStopAndSave: () -> Unit,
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

        // Control panel: the five numeric parameters, +/- and direct entry.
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
            onGaitNext = onGaitNext,
            onGaitPrevious = onGaitPrevious,
            onDriveMode = onDriveMode,
            onStopAndSave = onStopAndSave,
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
            GeniaLogo(height = 34.dp)

            Spacer(Modifier.width(14.dp))

            val connected = state.connection.connected
            StatusDot(color = if (connected) HudSuccess else HudDanger)
            Spacer(Modifier.width(6.dp))
            Column {
                Text(
                    text = if (connected) "CONNECTED" else "DISCONNECTED",
                    style = HudLabelStyle,
                    color = if (connected) HudSuccess else HudDanger,
                )
                Text(
                    text = "${state.connection.robotIp}:${state.connection.commandPort}",
                    style = MonoValueStyle.copy(fontSize = 12.sp),
                    color = HudTextSecondary,
                )
            }

            Spacer(Modifier.width(18.dp))
            Column {
                Text("GAIT", style = HudLabelStyle, color = HudTextSecondary)
                Text(
                    text = state.gaitMode.label,
                    style = MonoValueStyle.copy(fontSize = 13.sp),
                    color = HudAccent,
                )
            }

            Spacer(Modifier.width(18.dp))
            Column {
                Text("STATE", style = HudLabelStyle, color = HudTextSecondary)
                Text(
                    text = state.status.label.uppercase(Locale.US),
                    style = MonoValueStyle.copy(fontSize = 13.sp),
                    color = HudTextPrimary,
                )
            }

            Spacer(Modifier.width(18.dp))
            Column {
                Text("BATTERY", style = HudLabelStyle, color = HudTextSecondary)
                Text(
                    text = "${state.telemetry.batteryLevel.toInt()} %",
                    style = MonoValueStyle.copy(fontSize = 13.sp),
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
            ) {
                Text("NETWORK", style = HudLabelStyle, color = HudAccent)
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
                modifier = Modifier.height(44.dp),
            ) {
                Text(
                    text = "E-STOP",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp,
                )
            }

            if (state.emergencyStopped) {
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onClearEmergency,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text("RE-ARM", style = HudLabelStyle, color = HudWarning)
                }
            }
        }

        if (showConfig) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(HudSurface)
                    .border(1.dp, HudOutline, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NetworkField("Robot IP", ip, Modifier.weight(1.4f)) { ip = it }
                NetworkField("Cmd Port", commandPort, Modifier.weight(0.9f)) { commandPort = it }
                NetworkField("Local Port", localPort, Modifier.weight(0.9f)) { localPort = it }
                NetworkField("Telem. Port", telemetryPort, Modifier.weight(0.9f)) { telemetryPort = it }

                Button(
                    onClick = {
                        onConnect(
                            ip,
                            commandPort.toIntOrNull() ?: ConnectionState.DEFAULT_COMMAND_PORT,
                            localPort.toIntOrNull() ?: ConnectionState.DEFAULT_LOCAL_PORT,
                            telemetryPort.toIntOrNull() ?: ConnectionState.DEFAULT_TELEMETRY_PORT,
                        )
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = HudAccent, contentColor = HudBackground),
                ) {
                    Text("CONNECT", style = HudLabelStyle, color = HudBackground)
                }
                OutlinedButton(onClick = onDisconnect, shape = RoundedCornerShape(6.dp)) {
                    Text("DISCONNECT", style = HudLabelStyle, color = HudTextSecondary)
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
        textStyle = MonoValueStyle.copy(fontSize = 13.sp),
        modifier = modifier,
    )
}

// -------------------------------------------------------------------------
// Control panel: 5 parameters with - / + / numeric input / confirm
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
            unit = unitLabel(state.driveMode, isAngle = false),
            value = state.velocity.forward,
            range = velocityRange(state.driveMode, isAngle = false),
            step = velocityStep(state.driveMode, isAngle = false),
            onValue = { onVelocity(it, state.velocity.lateral, state.velocity.angular) },
        )
        ParameterRow(
            label = "Lateral Velocity",
            unit = unitLabel(state.driveMode, isAngle = false),
            value = state.velocity.lateral,
            range = velocityRange(state.driveMode, isAngle = false),
            step = velocityStep(state.driveMode, isAngle = false),
            onValue = { onVelocity(state.velocity.forward, it, state.velocity.angular) },
        )
        ParameterRow(
            label = "Angular Velocity",
            unit = unitLabel(state.driveMode, isAngle = true),
            value = state.velocity.angular,
            range = velocityRange(state.driveMode, isAngle = true),
            step = velocityStep(state.driveMode, isAngle = true),
            onValue = { onVelocity(state.velocity.forward, state.velocity.lateral, it) },
        )
        ParameterRow(
            label = "Pan Angle",
            unit = "°",
            value = state.orientation.pan,
            range = POSE_RANGE,
            step = POSE_STEP,
            onValue = { onOrientation(it, state.orientation.tilt) },
        )
        ParameterRow(
            label = "Tilt Angle",
            unit = "°",
            value = state.orientation.tilt,
            range = POSE_RANGE,
            step = POSE_STEP,
            onValue = { onOrientation(state.orientation.pan, it) },
        )

        if (!state.lastEvent.isNullOrBlank()) {
            Text(
                text = "› ${state.lastEvent}",
                style = MonoValueStyle.copy(fontSize = 11.sp),
                color = HudAccent,
            )
        }
    }
}

/**
 * Single parameter adjuster: `-` button, numeric input, `+` button and a `Set`
 * confirmation that validates the range before applying the value.
 */
@Composable
private fun ParameterRow(
    label: String,
    unit: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    onValue: (Float) -> Unit,
) {
    var text by remember { mutableStateOf(formatValue(value)) }
    var error by remember { mutableStateOf<String?>(null) }

    // Keep the text box in sync while the value changes from buttons or gamepad.
    val formatted = formatValue(value)
    if (error == null && text.toFloatOrNull() != value) {
        text = formatted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(HudSurfaceVariant)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1.3f)) {
            Text(label, style = HudLabelStyle, color = HudTextSecondary)
            Text(
                text = unit,
                style = HudLabelStyle.copy(fontSize = 8.sp),
                color = HudTextSecondary,
            )
        }

        StepButton("-", onClick = {
            error = null
            onValue((value - step).coerceIn(range.start, range.endInclusive))
        })

        Spacer(Modifier.width(6.dp))

        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                error = null
            },
            singleLine = true,
            isError = error != null,
            textStyle = MonoValueStyle.copy(fontSize = 13.sp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = {
                val parsed = text.replace(',', '.').trim().toFloatOrNull()
                when {
                    parsed == null -> error = "Invalid number"
                    parsed < range.start || parsed > range.endInclusive ->
                        error = "Range ${formatValue(range.start)}…${formatValue(range.endInclusive)}"
                    else -> {
                        error = null
                        onValue(parsed)
                        text = formatValue(parsed)
                    }
                }
            }),
            modifier = Modifier.width(104.dp),
        )

        Spacer(Modifier.width(6.dp))

        StepButton("+", onClick = {
            error = null
            onValue((value + step).coerceIn(range.start, range.endInclusive))
        })

        Spacer(Modifier.width(6.dp))

        OutlinedButton(
            onClick = {
                val parsed = text.replace(',', '.').trim().toFloatOrNull()
                when {
                    parsed == null -> error = "Invalid number"
                    parsed < range.start || parsed > range.endInclusive ->
                        error = "Range ${formatValue(range.start)}…${formatValue(range.endInclusive)}"
                    else -> {
                        error = null
                        onValue(parsed)
                        text = formatValue(parsed)
                    }
                }
            },
            shape = RoundedCornerShape(6.dp),
        ) {
            Text("SET", style = HudLabelStyle, color = HudAccent)
        }

        if (error != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = error.orEmpty(),
                style = HudLabelStyle,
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
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = HudBackground,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
            )
        }
    }
}

// -------------------------------------------------------------------------
// Actions, gait selector and drive mode
// -------------------------------------------------------------------------

@Composable
private fun ActionPanel(
    state: RobotUiState,
    onStandUp: () -> Unit,
    onSitDown: () -> Unit,
    onGaitSelected: (Int) -> Unit,
    onGaitNext: () -> Unit,
    onGaitPrevious: () -> Unit,
    onDriveMode: (DriveMode) -> Unit,
    onStopAndSave: () -> Unit,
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionButton(
                label = "STAND",
                sublabel = "A",
                color = HudSuccess,
                onClick = onStandUp,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "SIT",
                sublabel = "B",
                color = HudWarning,
                onClick = onSitDown,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "SAVE / STOP",
                sublabel = "STOP",
                color = HudTextSecondary,
                onClick = onStopAndSave,
                modifier = Modifier.weight(1f),
            )

            Spacer(Modifier.width(10.dp))

            Text("GAIT MODE", style = HudLabelStyle, color = HudTextSecondary)
            Spacer(Modifier.width(6.dp))
            OutlinedButton(onClick = onGaitPrevious, shape = RoundedCornerShape(6.dp)) {
                Text("◀ L1", style = HudLabelStyle, color = HudTextPrimary)
            }
            Spacer(Modifier.width(6.dp))
            OutlinedButton(onClick = onGaitNext, shape = RoundedCornerShape(6.dp)) {
                Text("R1 ▶", style = HudLabelStyle, color = HudTextPrimary)
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                        style = HudLabelStyle,
                        color = if (selected) HudBackground else HudTextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = HudOutline)
        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MODE", style = HudLabelStyle, color = HudTextSecondary)
            Spacer(Modifier.width(8.dp))
            DriveMode.entries.forEach { mode ->
                val selected = state.driveMode == mode
                OutlinedButton(
                    onClick = { onDriveMode(mode) },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (selected) HudAccent else HudTextSecondary,
                    ),
                ) {
                    Text(mode.label, style = HudLabelStyle)
                }
                Spacer(Modifier.width(6.dp))
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = String.format(
                    Locale.US,
                    "R %+.0f°  P %+.0f°  Y %+.0f°",
                    state.telemetry.rpy[0],
                    state.telemetry.rpy[1],
                    state.telemetry.rpy[2],
                ),
                style = MonoValueStyle.copy(fontSize = 12.sp),
                color = HudTextSecondary,
            )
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
            .size(9.dp)
            .clip(RoundedCornerShape(50))
            .background(color),
    )
}

@Composable
private fun ActionButton(
    label: String,
    sublabel: String,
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
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = HudLabelStyle,
                color = color,
            )
            Text(
                text = sublabel,
                style = HudLabelStyle.copy(fontSize = 8.sp),
                color = HudTextSecondary,
            )
        }
    }
}

// -------------------------------------------------------------------------
// Range / unit helpers
// -------------------------------------------------------------------------

/** Normalized [-1, 1] for axis mode (int16 with deadzone), physical values for complex mode. */
private val POSE_RANGE = -1f..1f
private const val POSE_STEP = 0.1f
private const val AXIS_STEP = 0.1f
private const val COMPLEX_STEP = 0.05f

private fun velocityRange(mode: DriveMode, isAngle: Boolean): ClosedFloatingPointRange<Float> =
    when (mode) {
        DriveMode.AXIS -> -1f..1f
        DriveMode.COMPLEX -> if (isAngle) {
            -Lite3Protocol.RANGE_COMPLEX_ANGULAR.toFloat()..Lite3Protocol.RANGE_COMPLEX_ANGULAR.toFloat()
        } else {
            -Lite3Protocol.RANGE_COMPLEX_X.toFloat()..Lite3Protocol.RANGE_COMPLEX_X.toFloat()
        }
    }

private fun velocityStep(mode: DriveMode, isAngle: Boolean): Float =
    if (mode == DriveMode.AXIS) AXIS_STEP else COMPLEX_STEP

private fun unitLabel(mode: DriveMode, isAngle: Boolean): String =
    when (mode) {
        DriveMode.AXIS -> "normalized [-1.00 … +1.00]"
        DriveMode.COMPLEX -> if (isAngle) "rad/s  [-1.50 … +1.50]" else "m/s  [-1.00 … +1.00]"
    }

private fun formatValue(value: Float): String = String.format(Locale.US, "%+.2f", value)
