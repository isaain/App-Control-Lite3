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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.controllite3.domain.ConnectionState
import com.example.controllite3.domain.DriveMode
import com.example.controllite3.domain.GaitMode
import com.example.controllite3.domain.RobotUiState
import com.example.controllite3.ui.components.GeniaLogo
import com.example.controllite3.ui.components.VirtualJoystick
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
 * Pantalla principal del HUD táctico.
 *
 * Layout para 1334x750 horizontal:
 * ```
 * ┌─────────────────────────────────────────────────────────────┐
 * │ [GenIA]  ● Conectado 192.168.1.120   Gait: Basic   [PARADA] │  barra superior
 * ├───────────────┬──────────────────────────┬──────────────────┤
 * │  Joystick L   │  Telemetría / Pose       │   Joystick R     │
 * │               │  valores + gait selector │                  │
 * └───────────────┴──────────────────────────┴──────────────────┘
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

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Joystick izquierdo: avance + lateral.
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                VirtualJoystick(
                    size = 150.dp,
                    enabled = !state.emergencyStopped,
                    onMove = { x, y -> onVelocity(y, x, state.velocity.angular) },
                    onRelease = { onVelocity(0f, 0f, state.velocity.angular) },
                )
            }

            // Centro: telemetría, acciones y selector de gait.
            CenterPanel(
                state = state,
                onStandUp = onStandUp,
                onSitDown = onSitDown,
                onGaitSelected = onGaitSelected,
                onGaitNext = onGaitNext,
                onGaitPrevious = onGaitPrevious,
                onDriveMode = onDriveMode,
                onStopAndSave = onStopAndSave,
                modifier = Modifier.weight(2f),
            )

            // Joystick derecho: giro (y con L2, pan/tilt de pose).
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                VirtualJoystick(
                    size = 150.dp,
                    enabled = !state.emergencyStopped,
                    onMove = { x, y ->
                        if (state.poseMode) {
                            onOrientation(x, y)
                        } else {
                            onVelocity(state.velocity.forward, state.velocity.lateral, x)
                        }
                    },
                    onRelease = {
                        if (state.poseMode) onOrientation(0f, 0f)
                        else onVelocity(state.velocity.forward, state.velocity.lateral, 0f)
                    },
                )
            }
        }
    }
}

// -------------------------------------------------------------------------
// Barra superior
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
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Logo GenIA en la esquina izquierda.
            GeniaLogo(height = 26.dp)

            Spacer(Modifier.width(14.dp))

            // Indicador de conexión.
            val connected = state.connection.connected
            StatusDot(color = if (connected) HudSuccess else HudDanger)
            Spacer(Modifier.width(6.dp))
            Column {
                Text(
                    text = if (connected) "CONECTADO" else "DESCONECTADO",
                    style = HudLabelStyle,
                    color = if (connected) HudSuccess else HudDanger,
                )
                Text(
                    text = "${state.connection.robotIp}:${state.connection.commandPort}",
                    style = MonoValueStyle.copy(fontSize = 12.sp),
                    color = HudTextSecondary,
                )
            }

            // Estado de marcha.
            Spacer(Modifier.width(18.dp))
            Column {
                Text("GAIT", style = HudLabelStyle, color = HudTextSecondary)
                Text(
                    text = state.gaitMode.label,
                    style = MonoValueStyle.copy(fontSize = 13.sp),
                    color = HudAccent,
                )
            }

            // Estado del robot (telemetría).
            Spacer(Modifier.width(18.dp))
            Column {
                Text("ESTADO", style = HudLabelStyle, color = HudTextSecondary)
                Text(
                    text = state.status.label.uppercase(Locale.US),
                    style = MonoValueStyle.copy(fontSize = 13.sp),
                    color = HudTextPrimary,
                )
            }

            // Batería.
            Spacer(Modifier.width(18.dp))
            Column {
                Text("BATERÍA", style = HudLabelStyle, color = HudTextSecondary)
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

            // Configuración de red.
            OutlinedButton(
                onClick = { showConfig = !showConfig },
                shape = RoundedCornerShape(6.dp),
            ) {
                Text("RED", style = HudLabelStyle, color = HudAccent)
            }

            Spacer(Modifier.width(8.dp))

            // Botón de parada de emergencia, siempre visible.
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
                    text = "PARADA",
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
                    Text("REARMAR", style = HudLabelStyle, color = HudWarning)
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
                NetworkField("IP robot", ip, Modifier.weight(1.4f)) { ip = it }
                NetworkField("Puerto cmd", commandPort, Modifier.weight(0.9f)) { commandPort = it }
                NetworkField("Puerto local", localPort, Modifier.weight(0.9f)) { localPort = it }
                NetworkField("Puerto telem.", telemetryPort, Modifier.weight(0.9f)) { telemetryPort = it }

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
                    Text("CONECTAR", style = HudLabelStyle, color = HudBackground)
                }
                OutlinedButton(onClick = onDisconnect, shape = RoundedCornerShape(6.dp)) {
                    Text("CORTAR", style = HudLabelStyle, color = HudTextSecondary)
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
// Panel central
// -------------------------------------------------------------------------

@Composable
private fun CenterPanel(
    state: RobotUiState,
    onStandUp: () -> Unit,
    onSitDown: () -> Unit,
    onGaitSelected: (Int) -> Unit,
    onGaitNext: () -> Unit,
    onGaitPrevious: () -> Unit,
    onDriveMode: (DriveMode) -> Unit,
    onStopAndSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(8.dp))
            .background(HudSurface)
            .border(1.dp, HudOutline, RoundedCornerShape(8.dp))
            .padding(8.dp),
    ) {
        // Valores en tiempo real.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ValueTile("VEL F", formatPercent(state.velocity.forward), Modifier.weight(1f))
            ValueTile("VEL L", formatPercent(state.velocity.lateral), Modifier.weight(1f))
            ValueTile("VEL A", formatPercent(state.velocity.angular), Modifier.weight(1f))
            ValueTile("PAN", formatPercent(state.orientation.pan), Modifier.weight(1f))
            ValueTile("TILT", formatPercent(state.orientation.tilt), Modifier.weight(1f))
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = HudOutline)
        Spacer(Modifier.height(8.dp))

        // Acciones principales.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionButton(
                label = "PARARSE",
                sublabel = "A",
                color = HudSuccess,
                onClick = onStandUp,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "SENTARSE",
                sublabel = "B",
                color = HudWarning,
                onClick = onSitDown,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "GUARDAR",
                sublabel = "STOP",
                color = HudTextSecondary,
                onClick = onStopAndSave,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = HudOutline)
        Spacer(Modifier.height(8.dp))

        // Selector de gait.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MODO DE CAMINATA", style = HudLabelStyle, color = HudTextSecondary)
            Spacer(Modifier.weight(1f))
            OutlinedButton(onClick = onGaitPrevious, shape = RoundedCornerShape(6.dp)) {
                Text("◀ L1", style = HudLabelStyle, color = HudTextPrimary)
            }
            Spacer(Modifier.width(6.dp))
            OutlinedButton(onClick = onGaitNext, shape = RoundedCornerShape(6.dp)) {
                Text("R1 ▶", style = HudLabelStyle, color = HudTextPrimary)
            }
        }

        Spacer(Modifier.height(6.dp))

        // Los 11 gaits no caben en una fila fija: fila horizontal desplazable.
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

        Spacer(Modifier.height(8.dp))

        // Modo de conducción + telemetría resumida.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("MODO", style = HudLabelStyle, color = HudTextSecondary)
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

            // Orientación del IMU (rpy).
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

        if (!state.lastEvent.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "› ${state.lastEvent}",
                style = MonoValueStyle.copy(fontSize = 11.sp),
                color = HudAccent,
            )
        }
    }
}

// -------------------------------------------------------------------------
// Componentes reutilizables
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
private fun ValueTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(HudSurfaceVariant)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = HudLabelStyle, color = HudTextSecondary)
        Text(value, style = MonoValueStyle, color = HudAccent)
    }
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

private fun formatPercent(value: Float): String =
    String.format(Locale.US, "%+.2f", value)
