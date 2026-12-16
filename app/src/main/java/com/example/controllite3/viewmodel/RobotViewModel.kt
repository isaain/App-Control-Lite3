package com.example.controllite3.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.controllite3.domain.BodyOrientation
import com.example.controllite3.domain.ConnectionState
import com.example.controllite3.domain.DriveMode
import com.example.controllite3.domain.GaitMode
import com.example.controllite3.domain.RobotController
import com.example.controllite3.domain.RobotUiState
import com.example.controllite3.domain.VelocityCommand
import com.example.controllite3.network.RobotNetworkClient
import com.example.controllite3.protocol.Lite3Codec
import com.example.controllite3.protocol.Lite3Protocol
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * ViewModel MVVM que implementa [RobotController].
 *
 * Mantiene el último [VelocityCommand] y [BodyOrientation] solicitados por el usuario
 * y los reenvía periódicamente al robot, porque el protocolo UDP del Lite3 tiene
 * timeouts (250 ms en Move Mode, 1 s en Pose Mode) y exige un streaming de ejes.
 */
class RobotViewModel : ViewModel(), RobotController {

    /** Cliente UDP. Se crea en el init porque necesita `viewModelScope`. */
    private lateinit var networkClient: RobotNetworkClient

    private val _uiState = MutableStateFlow(RobotUiState())
    val uiState: StateFlow<RobotUiState> = _uiState.asStateFlow()

    private val _velocity = MutableStateFlow(VelocityCommand())
    private val _orientation = MutableStateFlow(BodyOrientation())

    private var axisSenderJob: Job? = null
    private var connected = false

    init {
        networkClient = RobotNetworkClient(viewModelScope)

        // Sincroniza el estado de red/telemetría del cliente con el estado de UI.
        viewModelScope.launch {
            networkClient.state.collect { conn ->
                _uiState.update { it.copy(connection = conn) }
            }
        }
        viewModelScope.launch {
            networkClient.telemetry.collect { telemetry ->
                _uiState.update { it.copy(telemetry = telemetry) }
            }
        }
    }

    // ---------------------------------------------------------------------
    // Ciclo de vida de la conexión
    // ---------------------------------------------------------------------

    /** Configura IP/puertos y arranca el enlace UDP. */
    fun connect(
        robotIp: String,
        commandPort: Int,
        localPort: Int,
        telemetryPort: Int,
    ) {
        val connection = ConnectionState(
            robotIp = robotIp.trim(),
            commandPort = commandPort,
            localPort = localPort,
            telemetryPort = telemetryPort,
        )
        _uiState.update { it.copy(connection = connection, lastEvent = "Conectando a ${connection.robotIp}…") }
        networkClient.start(connection)
        connected = true
        startAxisSender()
    }

    /** Corta el enlace UDP. */
    fun disconnect() {
        connected = false
        axisSenderJob?.cancel()
        axisSenderJob = null
        networkClient.stop()
        _uiState.update {
            it.copy(
                connection = it.connection.copy(connected = false),
                lastEvent = "Desconectado",
            )
        }
    }

    /** Cambia el modo de conducción (ejes int16 vs comandos complejos double). */
    fun setDriveMode(mode: DriveMode) {
        _uiState.update { it.copy(driveMode = mode, lastEvent = "Modo: ${mode.label}") }
    }

    // ---------------------------------------------------------------------
    // RobotController
    // ---------------------------------------------------------------------

    override fun setVelocity(vel_f: Float, vel_l: Float, vel_a: Float) {
        if (_uiState.value.emergencyStopped) return
        val velocity = VelocityCommand(vel_f, vel_l, vel_a)
        _velocity.value = velocity
        _uiState.update { it.copy(velocity = velocity) }
        // Los ejes se envían de forma periódica desde [startAxisSender]; aquí
        // solo registramos la intención para no saturar el socket por evento.
    }

    override fun standUp() {
        if (!connected) return
        // 0x21010202 es un toggle: solo se envía si la telemetría dice que no está de pie.
        val state = _uiState.value
        if (state.connection.lastTelemetryAtMs > 0L) {
            when {
                state.isStanding -> {
                    _uiState.update { it.copy(lastEvent = "Ya está de pie (${state.status.label})") }
                    return
                }

                state.isSitting -> {
                    // Sentado (basic_state 1 o 7, tabla 2.2): el toggle nos pone de pie.
                }
            }
        }
        networkClient.sendSimple(Lite3Protocol.CMD_STAND_SIT_TOGGLE)
        _uiState.update { it.copy(emergencyStopped = false, lastEvent = "Stand up") }
    }

    override fun sitDown() {
        if (!connected) return
        val state = _uiState.value
        if (state.connection.lastTelemetryAtMs > 0L) {
            when {
                state.isSitting -> {
                    _uiState.update { it.copy(lastEvent = "Ya está sentado (${state.status.label})") }
                    return
                }

                state.isStanding -> {
                    // De pie / torque / AI (basic_state 6 o 16): el toggle nos sienta.
                }
            }
        }
        networkClient.sendSimple(Lite3Protocol.CMD_STAND_SIT_TOGGLE)
        _uiState.update { it.copy(lastEvent = "Sit down") }
    }

    override fun setGaitMode(mode: Int) {
        val gait = GaitMode.fromId(mode) ?: return
        if (!connected) return
        if (gait.isAiGait) {
            networkClient.sendSimple(gait.protocolCode)
        } else {
            // Los gaits de Move Mode requieren salir de Pose Mode / entrar en Move Mode.
            networkClient.sendSimple(Lite3Protocol.CMD_MOVE_MODE)
            networkClient.sendSimple(gait.protocolCode)
        }
        _uiState.update {
            it.copy(
                gaitMode = gait,
                poseMode = false,
                lastEvent = "Gait: ${gait.label}",
            )
        }
    }

    override fun setBodyOrientation(pan: Float, tilt: Float) {
        if (_uiState.value.emergencyStopped) return
        val orientation = BodyOrientation(pan.coerceIn(-1f, 1f), tilt.coerceIn(-1f, 1f))
        _orientation.value = orientation
        _uiState.update { it.copy(orientation = orientation) }

        // Si hay orientación solicitada, entramos en Pose Mode una única vez.
        if (!_uiState.value.poseMode && connected && (orientation.pan != 0f || orientation.tilt != 0f)) {
            networkClient.sendSimple(Lite3Protocol.CMD_POSE_MODE)
            _uiState.update { it.copy(poseMode = true, lastEvent = "Pose Mode") }
        }
    }

    override fun emergencyStop() {
        // Se envía siempre, incluso si el enlace aún no reporta telemetría.
        networkClient.sendSimple(Lite3Protocol.CMD_EMERGENCY_STOP)
        _velocity.value = VelocityCommand()
        _orientation.value = BodyOrientation()
        _uiState.update {
            it.copy(
                velocity = VelocityCommand(),
                orientation = BodyOrientation(),
                emergencyStopped = true,
                poseMode = false,
                lastEvent = "PARADA DE EMERGENCIA",
            )
        }
    }

    /** Parada ordenada con guardado y salida del programa de movimiento (0x21010C01). */
    fun stopAndSave() {
        networkClient.sendSimple(Lite3Protocol.CMD_STOP_AND_SAVE)
        _velocity.value = VelocityCommand()
        _uiState.update {
            it.copy(velocity = VelocityCommand(), lastEvent = "Parada y guardado")
        }
    }

    /** Limpia el flag de emergencia para permitir volver a mover el robot. */
    fun clearEmergencyStop() {
        _uiState.update { it.copy(emergencyStopped = false, lastEvent = "Emergencia despejada") }
    }

    // ---------------------------------------------------------------------
    // Envío periódico de ejes
    // ---------------------------------------------------------------------

    /**
     * Los ejes (Move Mode / Pose Mode) tienen que enviarse a >= 20 Hz para que el
     * firmware no los descarte por timeout. Este bucle reenvía la última intención
     * del usuario a [Lite3Protocol.AXIS_SEND_INTERVAL_MS].
     */
    private fun startAxisSender() {
        axisSenderJob?.cancel()
        axisSenderJob = viewModelScope.launch {
            while (isActive) {
                if (connected && !_uiState.value.emergencyStopped) {
                    sendCurrentAxes()
                }
                delay(Lite3Protocol.AXIS_SEND_INTERVAL_MS)
            }
        }
    }

    private fun sendCurrentAxes() {
        val state = _uiState.value
        val velocity = _velocity.value
        val orientation = _orientation.value

        if (state.poseMode) {
            // Pose Mode: los mismos ejes se reinterpretan como yaw (pan) y pitch (tilt).
            networkClient.sendAxis(
                Lite3Protocol.CMD_AXIS_TURN,
                Lite3Codec.normalizeAxis(orientation.pan, Lite3Protocol.DEADZONE_TURN),
            )
            networkClient.sendAxis(
                Lite3Protocol.CMD_AXIS_X,
                Lite3Codec.normalizeAxis(orientation.tilt, Lite3Protocol.DEADZONE_X),
            )
            return
        }

        when (state.driveMode) {
            DriveMode.AXIS -> {
                networkClient.sendAxis(
                    Lite3Protocol.CMD_AXIS_X,
                    Lite3Codec.normalizeAxis(velocity.forward, Lite3Protocol.DEADZONE_X),
                )
                networkClient.sendAxis(
                    Lite3Protocol.CMD_AXIS_Y,
                    Lite3Codec.normalizeAxis(velocity.lateral, Lite3Protocol.DEADZONE_Y),
                )
                networkClient.sendAxis(
                    Lite3Protocol.CMD_AXIS_TURN,
                    Lite3Codec.normalizeAxis(velocity.angular, Lite3Protocol.DEADZONE_TURN),
                )
            }

            DriveMode.COMPLEX -> {
                networkClient.sendComplexDouble(
                    Lite3Protocol.CMD_COMPLEX_X,
                    velocity.forward.toDouble() * Lite3Protocol.RANGE_COMPLEX_X,
                )
                networkClient.sendComplexDouble(
                    Lite3Protocol.CMD_COMPLEX_Y,
                    velocity.lateral.toDouble() * Lite3Protocol.RANGE_COMPLEX_Y,
                )
                networkClient.sendComplexDouble(
                    Lite3Protocol.CMD_COMPLEX_ANGULAR,
                    velocity.angular.toDouble() * Lite3Protocol.RANGE_COMPLEX_ANGULAR,
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (this::networkClient.isInitialized) networkClient.stop()
    }
}
