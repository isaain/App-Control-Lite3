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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel MVVM que implementa [RobotController].
 *
 * Mantiene el último [VelocityCommand] y [BodyOrientation] solicitados por el usuario
 * y los reenvía periódicamente al robot, porque el protocolo UDP del Lite3 tiene
 * timeouts (250 ms en Move Mode, 1 s en Pose Mode) y exige un streaming de ejes.
 *
 * **Autoconexión:** el `init` abre el enlace UDP con los valores **fijos** del Lite3
 * (`192.168.2.1`, Cmd 43893, Local 43893, Telem. 43897). El usuario no configura IP
 * ni puertos: no hay campos editables en la interfaz. Si el robot no responde, el
 * cliente reintenta cada ~2,5 s y la app sigue abierta.
 *
 * **Seguridad de hilo:** el `viewModelScope` corre en `Dispatchers.Main`. Por eso
 * *todo* lo que toque la red se desplaza explícitamente a [ioDispatcher] mediante
 * `withContext` — el streaming de ejes (`startAxisSender`), los envíos puntuales
 * (`standUp`, `sitDown`, `setGaitMode`, `emergencyStop`, `stopAndSave`) y el
 * lifecycle de la conexión (`connect` / `disconnect`). Así nunca se dispara
 * `android.os.NetworkOnMainThreadException` ni un `FATAL EXCEPTION`.
 */
class RobotViewModel : ViewModel(), RobotController {

    /** Cliente UDP. Se crea en el init porque necesita `viewModelScope`. */
    private lateinit var networkClient: RobotNetworkClient

    /** Dispatchers de I/O. Inyectable para tests. */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _uiState = MutableStateFlow(RobotUiState())
    val uiState: StateFlow<RobotUiState> = _uiState.asStateFlow()

    private val _velocity = MutableStateFlow(VelocityCommand())
    private val _orientation = MutableStateFlow(BodyOrientation())

    private var axisSenderJob: Job? = null

    @Volatile
    private var connected = false

    /** Último fallo de red reportado, para mostrarlo en el HUD. */
    @Volatile
    private var lastNetworkError: String? = null

    /**
     * Enlace fijo del Lite3: `192.168.2.1`, Cmd 43893, Local 43893, Telem. 43897.
     *
     * La IP y los puertos **no se editan desde la UI**; viven como constantes en
     * [ConnectionState] para que todos los módulos usen exactamente los mismos valores.
     */
    val fixedConnection: ConnectionState = ConnectionState.FIXED

    init {
        networkClient = RobotNetworkClient(viewModelScope)

        // Sincroniza el estado de red/telemetría del cliente con el estado de UI.
        // La recolección de StateFlows es puramente en memoria (no hace I/O).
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

        // **Autoconexión**: al abrir la app se intenta el enlace con los valores
        // fijos, sin que el usuario pulse nada. Si el robot no responde, el cliente
        // reintenta en segundo plano cada ~2,5 s y la app nunca se cierra.
        autoConnect()
    }

    // ---------------------------------------------------------------------
    // Ciclo de vida de la conexión
    // ---------------------------------------------------------------------

    /**
     * Conecta automáticamente con el enlace fijo del robot.
     *
     * Se llama desde `init`; es idempotente y segura de re-invocar (por ejemplo al
     * volver del estado `onStop`). No lanza nunca: los errores de socket se
     * reportan en el HUD y se reintentan.
     */
    fun autoConnect() {
        connect()
    }

    /**
     * Arranca el enlace UDP con la configuración **fija** del robot.
     *
     * Mantiene los parámetros antiguos solo por compatibilidad de firma: los
     * valores recibidos se ignoran y se usan siempre las constantes
     * [ConnectionState.FIXED_*], de modo que ninguna ruta de la app pueda abrir
     * un enlace a una IP o puerto no previstos.
     *
     * No lanza: cualquier fallo se reporta en el HUD y se reintenta automáticamente.
     */
    @Suppress("UNUSED_PARAMETER")
    fun connect(
        robotIp: String = fixedConnection.robotIp,
        commandPort: Int = fixedConnection.commandPort,
        localPort: Int = fixedConnection.localPort,
        telemetryPort: Int = fixedConnection.telemetryPort,
    ) {
        val connection = fixedConnection

        _uiState.update {
            it.copy(
                connection = connection,
                lastEvent = "Connecting to ${connection.robotIp}…",
            )
        }
        lastNetworkError = null

        // networkClient.start() lanza el trabajo de socket en Dispatchers.IO por su
        // cuenta; aquí solo marcamos el estado y arrancamos el bucle de ejes.
        runCatching { networkClient.start(connection) }
            .onFailure { onNetworkError(it) }
        connected = true
        startAxisSender()
    }

    /** Corta el enlace UDP. La UI ya no expone este botón; se conserva por API. */
    fun disconnect() {
        connected = false
        stopAxisSender()
        // stop() cierra sockets y cancela heartbeat/receive. Puede hacer I/O, así que
        // se llama desde I/O para no tocar el hilo principal.
        viewModelScope.launch(ioDispatcher) {
            runCatching { networkClient.stop() }
        }
        _uiState.update {
            it.copy(
                connection = it.connection.copy(connected = false),
                lastEvent = "Disconnected",
            )
        }
    }

    /** Cambia el modo de conducción (ejes int16 vs comandos complejos double). */
    fun setDriveMode(mode: DriveMode) {
        _uiState.update { it.copy(driveMode = mode, lastEvent = "Mode: ${mode.label}") }
    }

    // ---------------------------------------------------------------------
    // RobotController
    // ---------------------------------------------------------------------

    override fun setVelocity(vel_f: Float, vel_l: Float, vel_a: Float) {
        // Con E-STOP activo no se acepta mover: pero el comando de parada
        // (los 3 ejes a cero, que es lo que envía ZERO / STOP VEL) siempre
        // se aplica, para que el operador nunca se quede sin poder cortar.
        val allZero = vel_f == 0f && vel_l == 0f && vel_a == 0f
        if (_uiState.value.emergencyStopped && !allZero) return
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
                    _uiState.update { it.copy(lastEvent = "Already standing (${state.status.label})") }
                    return
                }

                state.isSitting -> {
                    // Sentado (basic_state 1 o 7, tabla 2.2): el toggle nos pone de pie.
                }
            }
        }
        sendSimpleSafely(Lite3Protocol.CMD_STAND_SIT_TOGGLE)
        _uiState.update { it.copy(emergencyStopped = false, lastEvent = "Stand up") }
    }

    override fun sitDown() {
        if (!connected) return
        val state = _uiState.value
        if (state.connection.lastTelemetryAtMs > 0L) {
            when {
                state.isSitting -> {
                    _uiState.update { it.copy(lastEvent = "Already sitting (${state.status.label})") }
                    return
                }

                state.isStanding -> {
                    // De pie / torque / AI (basic_state 6 o 16): el toggle nos sienta.
                }
            }
        }
        sendSimpleSafely(Lite3Protocol.CMD_STAND_SIT_TOGGLE)
        _uiState.update { it.copy(lastEvent = "Sit down") }
    }

    override fun setGaitMode(mode: Int) {
        val gait = GaitMode.fromId(mode) ?: return
        if (!connected) return
        viewModelScope.launch(ioDispatcher) {
            if (gait.isAiGait) {
                networkClient.sendSimple(gait.protocolCode)
            } else {
                // Los gaits de Move Mode requieren salir de Pose Mode / entrar en Move Mode.
                networkClient.sendSimple(Lite3Protocol.CMD_MOVE_MODE)
                networkClient.sendSimple(gait.protocolCode)
            }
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
            sendSimpleSafely(Lite3Protocol.CMD_POSE_MODE)
            _uiState.update { it.copy(poseMode = true, lastEvent = "Pose Mode") }
        }
    }

    override fun emergencyStop() {
        // Se envía siempre, incluso si el enlace aún no reporta telemetría.
        sendSimpleSafely(Lite3Protocol.CMD_EMERGENCY_STOP)
        _velocity.value = VelocityCommand()
        _orientation.value = BodyOrientation()
        _uiState.update {
            it.copy(
                velocity = VelocityCommand(),
                orientation = BodyOrientation(),
                emergencyStopped = true,
                poseMode = false,
                lastEvent = "EMERGENCY STOP",
            )
        }
    }

    /** Parada ordenada con guardado y salida del programa de movimiento (0x21010C01). */
    fun stopAndSave() {
        sendSimpleSafely(Lite3Protocol.CMD_STOP_AND_SAVE)
        _velocity.value = VelocityCommand()
        _uiState.update {
            it.copy(velocity = VelocityCommand(), lastEvent = "Stop and save")
        }
    }

    /** Limpia el flag de emergencia para permitir volver a mover el robot. */
    fun clearEmergencyStop() {
        _uiState.update { it.copy(emergencyStopped = false, lastEvent = "Emergency cleared") }
    }

    // ---------------------------------------------------------------------
    // Envío periódico de ejes
    // ---------------------------------------------------------------------

    /**
     * Los ejes (Move Mode / Pose Mode) tienen que enviarse a >= 20 Hz para que el
     * firmware no los descarte por timeout. Este bucle reenvía la última intención
     * del usuario a [Lite3Protocol.AXIS_SEND_INTERVAL_MS].
     *
     * El bucle corre en [Dispatchers.IO] para que `DatagramSocket.send` nunca
     * se ejecute en el hilo principal (causa del `NetworkOnMainThreadException`).
     */
    private fun startAxisSender() {
        axisSenderJob?.cancel()
        axisSenderJob = viewModelScope.launch(ioDispatcher) {
            while (isActive) {
                if (connected && !_uiState.value.emergencyStopped) {
                    try {
                        sendCurrentAxes()
                    } catch (e: Exception) {
                        // Ningún fallo de red debe matar este bucle ni la app.
                        onNetworkError(e)
                    }
                }
                delay(Lite3Protocol.AXIS_SEND_INTERVAL_MS)
            }
        }
    }

    private fun stopAxisSender() {
        axisSenderJob?.cancel()
        axisSenderJob = null
    }

    /**
     * Lanza el envío de un comando simple en [ioDispatcher] aislando cualquier
     * error de red (fire and forget: no bloquea al llamador ni lanza excepciones).
     */
    private fun sendSimpleSafely(code: Int) {
        viewModelScope.launch(ioDispatcher) {
            try {
                networkClient.sendSimple(code)
            } catch (e: Exception) {
                onNetworkError(e)
            }
        }
    }

    /**
     * Reenvía la intención actual de ejes/pose.
     *
     * Se invoca desde [startAxisSender], que ya corre en [Dispatchers.IO].
     */
    private suspend fun sendCurrentAxes() {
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

    // ---------------------------------------------------------------------
    // Errores
    // ---------------------------------------------------------------------

    /** Registra un fallo de red en el HUD sin propagar la excepción. */
    private fun onNetworkError(error: Throwable) {
        val message = error.message ?: error.javaClass.simpleName
        lastNetworkError = message
        _uiState.update { it.copy(lastEvent = "Network error: $message") }
    }

    /**
     * Cierre limpio: cancela el streaming de ejes, los sockets y las corrutinas.
     *
     * `onCleared` corre en el hilo principal, así que el cierre de sockets se hace
     * en un dispatcher de I/O con `NonCancellable`: `viewModelScope` ya está
     * cancelado aquí, pero el cierre de sockets debe completarse igualmente para
     * no dejar el puerto local 43893 retenido (provocaría `BindException` al
     * volver a abrir la app).
     */
    override fun onCleared() {
        stopAxisSender()
        connected = false
        if (this::networkClient.isInitialized) {
            val client = networkClient
            // Cierre en I/O, fuera del hilo principal y sin cancelable.
            runCatching {
                CoroutineScope(ioDispatcher).launch {
                    withContext(NonCancellable) {
                        runCatching { client.stop() }
                    }
                }
            }
        }
        super.onCleared()
    }
}

