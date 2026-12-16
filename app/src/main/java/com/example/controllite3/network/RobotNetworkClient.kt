package com.example.controllite3.network

import com.example.controllite3.domain.ConnectionState
import com.example.controllite3.domain.RobotTelemetry
import com.example.controllite3.protocol.Lite3Codec
import com.example.controllite3.protocol.Lite3Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * Cliente UDP del Lite3.
 *
 * Responsabilidades:
 *  - Enviar datagramas al motion host (IP/puerto configurables).
 *  - Enviar el heartbeat (`0x21040001`) a >= 2 Hz para que el robot no entre en timeout.
 *  - Escuchar en el puerto local las tramas `RobotStateUpload` (`0x0901`, 50 Hz).
 *
 * Todo el I/O corre en [Dispatchers.IO]. El estado observable es [state] y la última
 * telemetría válida [telemetry].
 */
class RobotNetworkClient(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcherProvider = DefaultDispatcherProvider,
) {

    /** Provee el dispatcher de I/O para poder sustituirlo en tests. */
    interface CoroutineDispatcherProvider {
        val io: kotlinx.coroutines.CoroutineDispatcher
    }

    object DefaultDispatcherProvider : CoroutineDispatcherProvider {
        override val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
    }

    private val _state = MutableStateFlow(ConnectionState())
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _telemetry = MutableStateFlow(RobotTelemetry())
    val telemetry: StateFlow<RobotTelemetry> = _telemetry.asStateFlow()

    /** Socket de envío (efímero) y socket de escucha (puerto local). */
    private var sendSocket: DatagramSocket? = null
    private var receiveSocket: DatagramSocket? = null

    private var heartbeatJob: Job? = null
    private var receiveJob: Job? = null

    @Volatile
    private var targetAddress: InetAddress? = null

    @Volatile
    private var targetPort: Int = ConnectionState.DEFAULT_COMMAND_PORT

    @Volatile
    private var running: Boolean = false

    /**
     * Arranca el cliente con la configuración de red indicada.
     * Si ya había una sesión activa, la reinicia.
     */
    fun start(connection: ConnectionState) {
        stop()
        running = true
        _state.value = connection.copy(
            connected = false,
            lastTelemetryAtMs = 0L,
            packetsSent = 0L,
            packetsReceived = 0L,
            lastError = null,
        )

        scope.launch(ioDispatcher.io) {
            try {
                openSockets(connection)
                withContext(ioDispatcher.io) {
                    startReceiveLoop()
                    startHeartbeatLoop()
                }
            } catch (e: IOException) {
                fail("No se pudo abrir el socket UDP: ${e.message}")
            } catch (_: IllegalArgumentException) {
                fail("Dirección IP inválida: ${connection.robotIp}")
            }
        }
    }

    /** Cierra sockets y detiene las corrutinas de heartbeat y recepción. */
    fun stop() {
        running = false
        heartbeatJob?.cancel()
        receiveJob?.cancel()
        heartbeatJob = null
        receiveJob = null
        runCatching { sendSocket?.close() }
        runCatching { receiveSocket?.close() }
        sendSocket = null
        receiveSocket = null
        _state.value = _state.value.copy(connected = false)
    }

    /**
     * Envía un datagrama al robot.
     * @return true si se envió correctamente.
     */
    fun send(datagram: ByteArray): Boolean {
        val socket = sendSocket ?: return false
        val address = targetAddress ?: return false
        return try {
            val packet = DatagramPacket(datagram, datagram.size, address, targetPort)
            socket.send(packet)
            _state.value = _state.value.copy(
                packetsSent = _state.value.packetsSent + 1,
                lastSendAtMs = System.currentTimeMillis(),
                lastError = null,
            )
            true
        } catch (e: IOException) {
            fail("Error enviando UDP: ${e.message}")
            false
        }
    }

    /** Envía un comando simple (`type = 0`). */
    fun sendSimple(code: Int): Boolean = send(Lite3Codec.simpleCommand(code))

    /** Envía un comando de eje con valor int16. */
    fun sendAxis(code: Int, value: Int): Boolean = send(Lite3Codec.axisCommand(code, value))

    /** Envía un comando complejo con payload double. */
    fun sendComplexDouble(code: Int, value: Double): Boolean =
        send(Lite3Codec.complexDoubleCommand(code, value))

    // ---------------------------------------------------------------------
    // Internos
    // ---------------------------------------------------------------------

    private fun openSockets(connection: ConnectionState) {
        targetAddress = InetAddress.getByName(connection.robotIp)
        targetPort = connection.commandPort

        // Socket de envío: puerto efímero, con timeout corto para no bloquear.
        sendSocket = DatagramSocket().apply {
            soTimeout = 100
            broadcast = false
        }

        // Socket de escucha: bind al puerto local. Reutilizamos el mismo si
        // coincide con el puerto de envío para no chocar con SO_REUSEADDR.
        receiveSocket = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = false
                soTimeout = 200
                bind(java.net.InetSocketAddress(connection.localPort))
            }
        } catch (e: Exception) {
            // Fallback: no poder hacer bind del puerto de telemetría no debe
            // impedir el envío de comandos.
            fail("No se pudo escuchar en el puerto ${connection.localPort}: ${e.message}")
            null
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(ioDispatcher.io) {
            while (running && isActive) {
                sendSimple(Lite3Protocol.CMD_HEARTBEAT)
                delay(Lite3Protocol.HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun startReceiveLoop() {
        receiveJob?.cancel()
        receiveJob = scope.launch(ioDispatcher.io) {
            val socket = receiveSocket ?: return@launch
            val buffer = ByteArray(2048)
            while (running && isActive) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val length = packet.length
                    val parsed = Lite3Codec.parse(buffer, length)
                    when (parsed) {
                        is Lite3Codec.Parsed.StateUpload -> onTelemetry(parsed.telemetry)
                        is Lite3Codec.Parsed.Unknown -> {
                            // Trama válida pero no procesada: solo refrescamos la hora
                            // de recepción para que el HUD muestre enlace vivo.
                            _state.value = _state.value.copy(
                                packetsReceived = _state.value.packetsReceived + 1,
                                lastTelemetryAtMs = System.currentTimeMillis(),
                            )
                        }
                        Lite3Codec.Parsed.Invalid -> Unit
                    }
                } catch (e: SocketTimeoutException) {
                    // Normal: volvemos a esperar.
                } catch (e: IOException) {
                    if (running) fail("Socket de recepción cerrado: ${e.message}")
                    break
                }
            }
        }
    }

    private fun onTelemetry(telemetry: RobotTelemetry) {
        _telemetry.value = telemetry
        val now = System.currentTimeMillis()
        _state.value = _state.value.copy(
            connected = true,
            lastTelemetryAtMs = now,
            packetsReceived = _state.value.packetsReceived + 1,
        )
    }

    private fun fail(message: String) {
        _state.value = _state.value.copy(connected = false, lastError = message)
    }
}
