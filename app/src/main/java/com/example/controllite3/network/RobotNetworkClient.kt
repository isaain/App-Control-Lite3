package com.example.controllite3.network

import com.example.controllite3.domain.ConnectionState
import com.example.controllite3.domain.RobotTelemetry
import com.example.controllite3.protocol.Lite3Codec
import com.example.controllite3.protocol.Lite3Protocol
import kotlinx.coroutines.CoroutineDispatcher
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
import java.net.BindException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Cliente UDP del Lite3.
 *
 * Responsabilidades:
 *  - Enviar datagramas al motion host (IP/puerto configurables).
 *  - Enviar el heartbeat (`0x21040001`) a >= 2 Hz para que el robot no entre en timeout.
 *  - Escuchar en el puerto local las tramas `RobotStateUpload` (`0x0901`, 50 Hz).
 *
 * **Seguridad de hilo:** *ninguna* operación de socket (creación/bind, `send`, `receive`
 * o resolución de `InetAddress`) se ejecuta en el hilo principal. La API pública de
 * envío es [suspend] y se fuerza a [ioDispatcher] mediante `withContext`, de modo que
 * aunque el llamador esté en `Dispatchers.Main` el tráfico real siempre ocurre en I/O
 * y nunca se dispara `android.os.NetworkOnMainThreadException`.
 *
 * Además, *todas* las operaciones de red están envueltas en `try/catch`: un fallo de
 * red se traduce en un mensaje en [ConnectionState.lastError] y jamás propaga una
 * excepción fatal que cierre la `Activity`.
 */
class RobotNetworkClient(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcherProvider = DefaultDispatcherProvider,
) {

    /** Provee el dispatcher de I/O para poder sustituirlo en tests. */
    interface CoroutineDispatcherProvider {
        val io: CoroutineDispatcher
    }

    object DefaultDispatcherProvider : CoroutineDispatcherProvider {
        override val io: CoroutineDispatcher = Dispatchers.IO
    }

    private val _state = MutableStateFlow(ConnectionState())
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _telemetry = MutableStateFlow(RobotTelemetry())
    val telemetry: StateFlow<RobotTelemetry> = _telemetry.asStateFlow()

    /** Socket de envío (puerto efímero) y socket de escucha (puerto local). */
    @Volatile
    private var sendSocket: DatagramSocket? = null

    @Volatile
    private var receiveSocket: DatagramSocket? = null

    private var heartbeatJob: Job? = null
    private var receiveJob: Job? = null

    @Volatile
    private var targetAddress: InetAddress? = null

    @Volatile
    private var targetPort: Int = ConnectionState.DEFAULT_COMMAND_PORT

    @Volatile
    private var running: Boolean = false

    /** Puerto donde escuchamos telemetría (informativo, para el HUD). */
    @Volatile
    private var telemetryPort: Int = ConnectionState.DEFAULT_TELEMETRY_PORT

    /**
     * Arranca el cliente con la configuración de red indicada.
     * Si ya había una sesión activa, la cierra limpiamente antes de abrir la nueva.
     *
     * No lanza: cualquier fallo se reporta en [state].`lastError`.
     */
    fun start(connection: ConnectionState) {
        // Cierra cualquier sesión previa antes de abrir sockets nuevos, para no
        // dejar puertos "colgados" que provoquen BindException en el siguiente intento.
        stop()

        val validation = validate(connection)
        if (validation != null) {
            _state.value = connection.copy(connected = false, lastError = validation)
            return
        }

        running = true
        telemetryPort = connection.telemetryPort
        _state.value = connection.copy(
            connected = false,
            lastTelemetryAtMs = 0L,
            lastSendAtMs = 0L,
            packetsSent = 0L,
            packetsReceived = 0L,
            lastError = null,
        )

        scope.launch(ioDispatcher.io) {
            // openSockets hace resolución DNS + bind: siempre en I/O.
            val opened = openSockets(connection)
            if (opened) {
                startReceiveLoop()
                startHeartbeatLoop()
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
        // El cierre de sockets puede hacer I/O en algunos OEM; se hace en I/O.
        val previousSend = sendSocket
        val previousReceive = receiveSocket
        sendSocket = null
        receiveSocket = null
        closeQuietly(previousSend)
        closeQuietly(previousReceive)
        _state.value = _state.value.copy(connected = false)
    }

    /**
     * Envía un datagrama al robot.
     *
     * Es [suspend] y siempre ejecuta el `send` real en [ioDispatcher], incluso si
     * se invoca desde `Dispatchers.Main`.
     *
     * @return true si se envió correctamente.
     */
    suspend fun send(datagram: ByteArray): Boolean = withContext(ioDispatcher.io) {
        val socket = sendSocket
        val address = targetAddress
        if (socket == null || address == null || socket.isClosed) return@withContext false

        try {
            val packet = DatagramPacket(datagram, datagram.size, address, targetPort)
            socket.send(packet)
            _state.value = _state.value.copy(
                packetsSent = _state.value.packetsSent + 1,
                lastSendAtMs = System.currentTimeMillis(),
                lastError = null,
            )
            true
        } catch (e: IOException) {
            fail(describe("Error enviando UDP", e))
            false
        } catch (e: SecurityException) {
            fail(describe("Permiso de red denegado", e))
            false
        } catch (e: RuntimeException) {
            // Red de seguridad: SocketException no-IOException, IllegalStateException, etc.
            fail(describe("Fallo inesperado en el envío UDP", e))
            false
        }
    }

    /** Envía un comando simple (`type = 0`). */
    suspend fun sendSimple(code: Int): Boolean = send(Lite3Codec.simpleCommand(code))

    /** Envía un comando de eje con valor int16. */
    suspend fun sendAxis(code: Int, value: Int): Boolean =
        send(Lite3Codec.axisCommand(code, value))

    /** Envía un comando complejo con payload double. */
    suspend fun sendComplexDouble(code: Int, value: Double): Boolean =
        send(Lite3Codec.complexDoubleCommand(code, value))

    // ---------------------------------------------------------------------
    // Internos (siempre ejecutados dentro de ioDispatcher.io)
    // ---------------------------------------------------------------------

    /** Devuelve un mensaje de error de configuración, o null si es válida. */
    private fun validate(connection: ConnectionState): String? {
        val ip = connection.robotIp.trim()
        if (ip.isEmpty()) return "Dirección IP vacía"
        if (connection.commandPort !in PORT_RANGE) {
            return "Cmd Port fuera de rango (1..65535): ${connection.commandPort}"
        }
        if (connection.localPort !in PORT_RANGE) {
            return "Local Port fuera de rango (1..65535): ${connection.localPort}"
        }
        if (connection.telemetryPort !in PORT_RANGE) {
            return "Telem. Port fuera de rango (1..65535): ${connection.telemetryPort}"
        }
        return null
    }

    /**
     * Resuelve la IP y crea/enlaza los sockets. Se ejecuta en I/O.
     *
     * Devuelve false si ni siquiera se pudo crear el socket de envío (error fatal);
     * un fallo de `bind` del puerto local solo degrada el recepción de telemetría.
     */
    private suspend fun openSockets(connection: ConnectionState): Boolean = withContext(ioDispatcher.io) {
        // 1) Resolución de nombre (puede bloquear / lanzar UnknownHostException).
        val address = try {
            InetAddress.getByName(connection.robotIp.trim())
        } catch (e: UnknownHostException) {
            fail("IP/host inválido: ${connection.robotIp} (${e.message})")
            running = false
            return@withContext false
        } catch (e: SecurityException) {
            fail(describe("Sin permiso para resolver ${connection.robotIp}", e))
            running = false
            return@withContext false
        } catch (e: RuntimeException) {
            fail(describe("No se pudo resolver ${connection.robotIp}", e))
            running = false
            return@withContext false
        }

        targetAddress = address
        targetPort = connection.commandPort

        // 2) Socket de envío: puerto efímero.
        sendSocket = try {
            DatagramSocket().apply {
                soTimeout = SEND_TIMEOUT_MS
                broadcast = false
            }
        } catch (e: SocketException) {
            fail(describe("No se pudo crear el socket UDP de envío", e))
            running = false
            return@withContext false
        } catch (e: IOException) {
            fail(describe("No se pudo crear el socket UDP de envío", e))
            running = false
            return@withContext false
        } catch (e: SecurityException) {
            fail(describe("Sin permiso para abrir el socket UDP", e))
            running = false
            return@withContext false
        } catch (e: RuntimeException) {
            fail(describe("Fallo inesperado creando el socket UDP", e))
            running = false
            return@withContext false
        }

        // 3) Socket de escucha: bind al puerto local con reuseAddress.
        receiveSocket = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = false
                soTimeout = RECEIVE_TIMEOUT_MS
                bind(InetSocketAddress(connection.localPort))
            }
        } catch (e: BindException) {
            // Otro proceso retiene el puerto: no bloquea el envío de comandos.
            fail("Puerto local ${connection.localPort} en uso (${e.message})")
            null
        } catch (e: SocketException) {
            fail("No se pudo escuchar en el puerto ${connection.localPort}: ${e.message}")
            null
        } catch (e: IOException) {
            fail("No se pudo escuchar en el puerto ${connection.localPort}: ${e.message}")
            null
        } catch (e: SecurityException) {
            fail("Sin permiso para escuchar en ${connection.localPort}")
            null
        } catch (e: RuntimeException) {
            fail("Fallo inesperado abriendo el puerto ${connection.localPort}: ${e.message}")
            null
        }

        true
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(ioDispatcher.io) {
            while (running && isActive) {
                send(Lite3Codec.simpleCommand(Lite3Protocol.CMD_HEARTBEAT))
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
                    if (length <= 0) continue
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
                } catch (_: SocketTimeoutException) {
                    // Normal: volvemos a esperar.
                } catch (e: IOException) {
                    if (running) fail("Socket de recepción cerrado: ${e.message}")
                    break
                } catch (e: RuntimeException) {
                    // Un datagrama malformado nunca debe matar el bucle.
                    if (running) fail(describe("Trama inválida", e))
                } catch (e: SecurityException) {
                    if (running) fail(describe("Permiso denegado en recepción", e))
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

    /** Cierra un socket ignorando cualquier error (se llama fuera del hilo principal). */
    private fun closeQuietly(socket: DatagramSocket?) {
        if (socket == null) return
        try {
            socket.close()
        } catch (_: Exception) {
            // Nada que hacer: el socket ya está inservible.
        }
    }

    private fun fail(message: String) {
        _state.value = _state.value.copy(connected = false, lastError = message)
    }

    private fun describe(prefix: String, error: Throwable): String =
        "$prefix: ${error.message ?: error.javaClass.simpleName}"

    private companion object {
        val PORT_RANGE = 1..65535
        const val SEND_TIMEOUT_MS = 100
        const val RECEIVE_TIMEOUT_MS = 200
    }
}
