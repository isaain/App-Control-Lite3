package com.example.controllite3.protocol

import com.example.controllite3.domain.RobotTelemetry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Serialización y deserialización de las tramas UDP del Lite3.
 *
 * Todo el protocolo es little-endian. La cabecera es siempre de
 * [Lite3Protocol.HEADER_SIZE] bytes:
 *
 * ```
 * [0..3]  uint32 code
 * [4..7]  uint32 paramters_size
 * [8..11] uint32 type
 * [12..]  data (si paramters_size > 0)
 * ```
 *
 * Esta clase es pura (sin dependencias de Android) para poder testearla en JVM.
 */
object Lite3Codec {

    // ---------------------------------------------------------------------
    // Codificación (PC -> robot)
    // ---------------------------------------------------------------------

    /** Construye un comando simple: `type = 0`, `paramters_size = 0`. */
    fun simpleCommand(code: Int): ByteArray {
        val buffer = ByteBuffer.allocate(Lite3Protocol.HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(code)
        buffer.putInt(0) // paramters_size = 0
        buffer.putInt(Lite3Protocol.TYPE_SIMPLE)
        return buffer.array()
    }

    /**
     * Construye un comando simple con un valor `int16` en el campo `value`.
     *
     * Se usa para los ejes de Move Mode / AI State: el valor viaja en los 4 bytes
     * de `paramters_size` (el head indica un valor único, no un tamaño de payload).
     */
    fun axisCommand(code: Int, value: Int): ByteArray {
        val clamped = value.coerceIn(-Lite3Protocol.AXIS_MAX, Lite3Protocol.AXIS_MAX)
        val buffer = ByteBuffer.allocate(Lite3Protocol.HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(code)
        buffer.putShort(clamped.toShort())
        buffer.putShort(0) // padding hasta completar los 4 bytes de `paramters_size`
        buffer.putInt(Lite3Protocol.TYPE_SIMPLE)
        return buffer.array()
    }

    /** Construye un comando complejo con un payload `double` little-endian. */
    fun complexDoubleCommand(code: Int, value: Double): ByteArray {
        val payloadSize = 8
        val buffer = ByteBuffer.allocate(Lite3Protocol.HEADER_SIZE + payloadSize)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(code)
        buffer.putInt(payloadSize)
        buffer.putInt(Lite3Protocol.TYPE_COMPLEX)
        buffer.putDouble(value)
        return buffer.array()
    }

    /**
     * Construye un comando complejo con payload arbitrario.
     * @param data payload ya serializado en little-endian.
     */
    fun complexCommand(code: Int, data: ByteArray): ByteArray {
        val buffer = ByteBuffer.allocate(Lite3Protocol.HEADER_SIZE + data.size)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(code)
        buffer.putInt(data.size)
        buffer.putInt(Lite3Protocol.TYPE_COMPLEX)
        buffer.put(data)
        return buffer.array()
    }

    // ---------------------------------------------------------------------
    // Escalado de ejes
    // ---------------------------------------------------------------------

    /**
     * Convierte un eje normalizado [-1, 1] al entero del protocolo aplicando la deadzone.
     * Por debajo de la deadzone devuelve 0, por encima reescala a [-AXIS_MAX, AXIS_MAX].
     */
    fun normalizeAxis(normalized: Float, deadzone: Int): Int {
        val clamped = normalized.coerceIn(-1f, 1f)
        val raw = (clamped * Lite3Protocol.AXIS_MAX).roundToInt()
        val absRaw = kotlin.math.abs(raw)
        if (absRaw <= deadzone) return 0
        val usable = Lite3Protocol.AXIS_MAX - deadzone
        val rescaled = ((absRaw - deadzone) * Lite3Protocol.AXIS_MAX.toFloat() / usable)
            .roundToInt()
        return if (raw < 0) -rescaled else rescaled
    }

    // ---------------------------------------------------------------------
    // Decodificación (robot -> PC)
    // ---------------------------------------------------------------------

    /** Cabecera decodificada. */
    data class Header(
        val code: Int,
        val parametersSize: Int,
        val type: Int,
    )

    /** Resultado del parseo de un datagrama entrante. */
    sealed interface Parsed {
        /** No es una trama válida del Lite3. */
        data object Invalid : Parsed

        /** Trama válida pero de un código que no procesamos. */
        data class Unknown(val header: Header, val payloadSize: Int) : Parsed

        /** Telemetría `0x0901`. */
        data class StateUpload(val telemetry: RobotTelemetry) : Parsed
    }

    /** Lee la cabecera si el datagrama es lo bastante grande. */
    fun parseHeader(data: ByteArray, length: Int = data.size): Header? {
        if (length < Lite3Protocol.HEADER_SIZE) return null
        val buffer = ByteBuffer.wrap(data, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        return Header(
            code = buffer.int,
            parametersSize = buffer.int,
            type = buffer.int,
        )
    }

    /**
     * Parsea un datagrama completo.
     *
     * El motion host envía `RobotStateUpload` (`0x0901`, `type = 1`) a 50 Hz. El
     * payload contiene, en este orden, los campos del struct de estado; los
     * campos ausentes (firmware antiguo) se quedan en el valor por defecto.
     */
    fun parse(data: ByteArray, length: Int = data.size): Parsed {
        val header = parseHeader(data, length) ?: return Parsed.Invalid

        // El tamaño del payload es el menor entre el declarado y lo que llegó.
        val declaredPayload = header.parametersSize.coerceAtLeast(0)
        val availablePayload = (length - Lite3Protocol.HEADER_SIZE).coerceAtLeast(0)
        val payloadSize = minOf(declaredPayload, availablePayload)

        if (header.code != Lite3Protocol.CODE_ROBOT_STATE_UPLOAD) {
            return Parsed.Unknown(header, payloadSize)
        }
        if (header.type != Lite3Protocol.TYPE_COMPLEX || payloadSize <= 0) {
            return Parsed.Invalid
        }
        return Parsed.StateUpload(parseStateUpload(data, Lite3Protocol.HEADER_SIZE, payloadSize))
    }

    /**
     * Lee `RobotStateUpload` desde `data[offset ..< offset + size]`.
     *
     * Layout (little-endian), en el orden exacto del struct de la documentación:
     * ```
     *   0  int32  robot_basic_state
     *   4  int32  robot_gait_state
     *   8  int32  robot_policy_state
     *  12  float  rpy[3]          (roll, pitch, yaw)
     *  24  float  rpy_vel[3]
     *  36  float  xyz_acc[3]
     *  48  float  pos_world[3]
     *  60  float  vel_world[3]
     *  72  float  vel_body[3]
     *  84  int32  touch_down_and_stair_trot
     *  88  int32  is_charging
     *  92  int32  error_state
     *  96  int32  robot_motion_state
     * 100  float  battery_level
     * 104  int32  task_state
     * 108  int32  is_robot_need_move
     * 112  int32  zero_position_flag
     * 116  int32  is_after_first_start
     * 120  int32  is_voice_ctrl_enable
     * 124  float  ultrasound[2]
     * ```
     * Los campos que no quepan en el payload recibido no se leen y se quedan en 0.
     */
    fun parseStateUpload(data: ByteArray, offset: Int, size: Int): RobotTelemetry {
        val end = offset + size
        val buffer = ByteBuffer.wrap(data, 0, end).order(ByteOrder.LITTLE_ENDIAN).apply {
            position(offset)
        }

        fun has(n: Int) = buffer.position() + n <= end
        fun readInt(): Int = if (has(4)) buffer.int else { buffer.position(minOf(end, buffer.position())); 0 }
        fun readFloat(): Float = if (has(4)) buffer.float else { buffer.position(minOf(end, buffer.position())); 0f }
        fun readFloatArray(count: Int): FloatArray {
            val out = FloatArray(count)
            for (i in 0 until count) out[i] = readFloat()
            return out
        }

        val basicState = readInt()
        val gaitState = readInt()
        val policyState = readInt()
        val rpy = readFloatArray(3)
        val rpyVel = readFloatArray(3)
        val xyzAcc = readFloatArray(3)
        val posWorld = readFloatArray(3)
        val velWorld = readFloatArray(3)
        val velBody = readFloatArray(3)
        val touchDownAndStairTrot = readInt()
        val isCharging = readInt()
        val errorState = readInt()
        val robotMotionState = readInt()
        val battery = readFloat()
        val taskState = readInt()
        val isRobotNeedMove = readInt()
        val zeroPositionFlag = readInt()
        val isAfterFirstStart = readInt()
        val isVoiceCtrlEnable = readInt()
        val ultrasound = readFloatArray(2)

        return RobotTelemetry(
            receivedAtMs = System.currentTimeMillis(),
            robotBasicState = basicState,
            robotGaitState = gaitState,
            robotPolicyState = policyState,
            rpy = rpy,
            rpyVel = rpyVel,
            xyzAcc = xyzAcc,
            posWorld = posWorld,
            velWorld = velWorld,
            velBody = velBody,
            touchDownAndStairTrot = touchDownAndStairTrot,
            isCharging = isCharging,
            errorState = errorState,
            robotMotionState = robotMotionState,
            batteryLevel = battery,
            taskState = taskState,
            isRobotNeedMove = isRobotNeedMove,
            zeroPositionFlag = zeroPositionFlag,
            isAfterFirstStart = isAfterFirstStart,
            isVoiceCtrlEnable = isVoiceCtrlEnable,
            ultrasound = ultrasound,
            rawLength = size + Lite3Protocol.HEADER_SIZE,
        )
    }
}
