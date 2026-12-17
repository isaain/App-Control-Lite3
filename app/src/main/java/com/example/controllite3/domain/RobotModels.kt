package com.example.controllite3.domain

/**
 * Modelos de dominio para el control del DeepRobotics Lite3.
 *
 * Las unidades y rangos de cada eje provienen del protocolo UDP del motion host
 * (ver [com.example.controllite3.protocol.Lite3Protocol]):
 *
 *  - Modo ejes (Move Mode / AI State): enteros en [-32767, 32767] con deadzone.
 *  - Modo comandos complejos: doubles con rangos físicos reales.
 */

/** Movimiento del cuerpo, normalizado en [-1, 1] para que la UI sea agnóstica al modo. */
data class VelocityCommand(
    /** Avance frontal. +1 = adelante (mapeado al eje Y del stick izquierdo). */
    val forward: Float = 0f,
    /** Desplazamiento lateral. +1 = izquierda (mapeado al eje X del stick izquierdo). */
    val lateral: Float = 0f,
    /** Velocidad angular / giro. +1 = izquierda (mapeado al eje X del stick derecho). */
    val angular: Float = 0f,
)

/** Orientación del cuerpo (gimbal del torso) sin desplazamiento. */
data class BodyOrientation(
    /** Giro lateral / yaw. +1 = izquierda. */
    val pan: Float = 0f,
    /** Rotación vertical / pitch. +1 = nariz arriba. */
    val tilt: Float = 0f,
)

/**
 * Modos de caminata seleccionables con [com.example.controllite3.domain.RobotController.setGaitMode].
 *
 * El entero [id] es el que recibe la API pública `setGaitMode(mode: Int)`.
 * [protocolCode] es el código UDP real que se envía (`type = 0`), tomado de la
 * sección 1.2.5 "Commands for Switching Between Different Gaits".
 */
enum class GaitMode(
    val id: Int,
    val label: String,
    val isAiGait: Boolean,
    val protocolCode: Int,
) {
    /** AI Gaits: trote básico (0x2101052A). */
    BASIC(0, "Basic", isAiGait = true, protocolCode = 0x2101052A),

    /** AI Gaits: trote rápido (0x2101052E). */
    FAST(1, "Fast", isAiGait = true, protocolCode = 0x2101052E),

    /** AI Gaits: salto (0x21010529). */
    JUMP(2, "Jump", isAiGait = true, protocolCode = 0x21010529),

    /** AI Gaits: marcha estacionaria (0x2101052C). */
    STAND_AI(3, "Stand (AI)", isAiGait = true, protocolCode = 0x2101052C),

    /** Move Mode: Flat gait in Slow gear (0x21010300). */
    FLAT_SLOW(4, "Flat Slow", isAiGait = false, protocolCode = 0x21010300),

    /** Move Mode: Flat gait in Medium gear (0x21010307). */
    FLAT_MEDIUM(5, "Flat Medium", isAiGait = false, protocolCode = 0x21010307),

    /** Move Mode: Flat gait in Fast gear (0x21010303). */
    FLAT_FAST(6, "Flat Fast", isAiGait = false, protocolCode = 0x21010303),

    /** Move Mode: Flat gait in Crawl gear (0x21010406). */
    FLAT_CRAWL(7, "Flat Crawl", isAiGait = false, protocolCode = 0x21010406),

    /** Move Mode: RUG gait in Grip gear (0x21010402). */
    RUG_GRIP(8, "RUG Grip", isAiGait = false, protocolCode = 0x21010402),

    /** Move Mode: RUG gait in General gear (0x21010401). */
    RUG_GENERAL(9, "RUG General", isAiGait = false, protocolCode = 0x21010401),

    /** Move Mode: RUG gait in H-Step gear (0x21010407). */
    RUG_HSTEP(10, "RUG H-Step", isAiGait = false, protocolCode = 0x21010407);

    companion object {
        fun fromId(id: Int): GaitMode? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Modo de conducción activo. Determina qué familia de comandos se usa para mover.
 */
enum class DriveMode(val label: String) {
    /** Move Mode / AI State: comandos simples con ejes int16. */
    AXIS("Move Mode"),

    /** Comandos complejos `type = 1` con velocidades en double (0x0140 / 0x0145 / 0x0141). */
    COMPLEX("Complex"),
}

/**
 * Estado del enlace UDP. La UI usa [telemetryAgeMs] para avisar si el robot deja de responder.
 *
 * La conexión con el Lite3 es **fija**: la IP y los puertos son constantes
 * ([FIXED_ROBOT_IP], [FIXED_COMMAND_PORT], [FIXED_LOCAL_PORT], [FIXED_TELEMETRY_PORT])
 * y no se editan desde la interfaz. Los campos se mantienen en el data class solo
 * para poder describir el enlace en pruebas y en el HUD.
 */
data class ConnectionState(
    val robotIp: String = FIXED_ROBOT_IP,
    val commandPort: Int = FIXED_COMMAND_PORT,
    val localPort: Int = FIXED_LOCAL_PORT,
    val telemetryPort: Int = FIXED_TELEMETRY_PORT,
    val connected: Boolean = false,
    val lastTelemetryAtMs: Long = 0L,
    val lastSendAtMs: Long = 0L,
    val packetsSent: Long = 0L,
    val packetsReceived: Long = 0L,
    val lastError: String? = null,
) {
    /** Antigüedad de la última telemetría en ms, o -1 si nunca llegó. */
    val telemetryAgeMs: Long
        get() = if (lastTelemetryAtMs == 0L) -1L else (System.currentTimeMillis() - lastTelemetryAtMs)

    companion object {
        /** IP fija del motion host del DeepRobotics Lite3. */
        const val FIXED_ROBOT_IP = "192.168.2.1"

        /** Puerto fijo de comandos (motion host). */
        const val FIXED_COMMAND_PORT = 43893

        /** Puerto local fijo donde escuchamos la telemetría. */
        const val FIXED_LOCAL_PORT = 43893

        /** Puerto fijo de telemetría del robot. */
        const val FIXED_TELEMETRY_PORT = 43897

        /** Alias históricos usados por el HUD y los tests. */
        const val DEFAULT_ROBOT_IP = FIXED_ROBOT_IP
        const val DEFAULT_COMMAND_PORT = FIXED_COMMAND_PORT
        const val DEFAULT_LOCAL_PORT = FIXED_LOCAL_PORT
        const val DEFAULT_TELEMETRY_PORT = FIXED_TELEMETRY_PORT

        /**
         * Enlace fijo que se usa al abrir la app: no hay campos editables en la UI.
         * El usuario nunca configura IP ni puertos.
         */
        val FIXED: ConnectionState = ConnectionState()
    }
}

/**
 * Telemetría decodificada de `RobotStateUpload` (code 0x0901, type 1, 50 Hz).
 *
 * El orden de los campos es el del struct `RobotStateUpload` de la documentación.
 */
data class RobotTelemetry(
    val receivedAtMs: Long = 0L,
    /** `robot_basic_state`. */
    val robotBasicState: Int = 0,
    /** `robot_gait_state`. */
    val robotGaitState: Int = 0,
    /** `robot_policy_state`. */
    val robotPolicyState: Int = 0,
    /** Roll, pitch, yaw en grados. */
    val rpy: FloatArray = FloatArray(3),
    /** Velocidad angular de los ángulos (deg/s). */
    val rpyVel: FloatArray = FloatArray(3),
    /** Aceleración del IMU (m/s^2). */
    val xyzAcc: FloatArray = FloatArray(3),
    /** Posición en el mundo (m). */
    val posWorld: FloatArray = FloatArray(3),
    /** Velocidad en el mundo (m/s). */
    val velWorld: FloatArray = FloatArray(3),
    /** Velocidad en el cuerpo (m/s). */
    val velBody: FloatArray = FloatArray(3),
    /** `touch_down_and_stair_trot`. */
    val touchDownAndStairTrot: Int = 0,
    /** `is_charging`. */
    val isCharging: Int = 0,
    /** `error_state`. */
    val errorState: Int = 0,
    /** `robot_motion_state`. */
    val robotMotionState: Int = 0,
    /** `battery_level`. */
    val batteryLevel: Float = 0f,
    /** `task_state`. */
    val taskState: Int = 0,
    /** `is_robot_need_move`. */
    val isRobotNeedMove: Int = 0,
    /** `zero_position_flag`. */
    val zeroPositionFlag: Int = 0,
    /** `is_after_first_start`. */
    val isAfterFirstStart: Int = 0,
    /** `is_voice_ctrl_enable`. */
    val isVoiceCtrlEnable: Int = 0,
    /** Dos sensores de ultrasonido (m). */
    val ultrasound: FloatArray = FloatArray(2),
    /** Tamaño del paquete recibido, para diagnóstico. */
    val rawLength: Int = 0,
) {
    /** Estado legible según la tabla 2.2 de la documentación. */
    val status: RobotStatus
        get() = RobotStatus.resolve(robotBasicState, robotGaitState, robotMotionState)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RobotTelemetry) return false
        return receivedAtMs == other.receivedAtMs &&
            robotBasicState == other.robotBasicState &&
            robotGaitState == other.robotGaitState &&
            robotPolicyState == other.robotPolicyState &&
            rpy.contentEquals(other.rpy) &&
            rpyVel.contentEquals(other.rpyVel) &&
            xyzAcc.contentEquals(other.xyzAcc) &&
            posWorld.contentEquals(other.posWorld) &&
            velWorld.contentEquals(other.velWorld) &&
            velBody.contentEquals(other.velBody) &&
            touchDownAndStairTrot == other.touchDownAndStairTrot &&
            isCharging == other.isCharging &&
            errorState == other.errorState &&
            robotMotionState == other.robotMotionState &&
            batteryLevel == other.batteryLevel &&
            taskState == other.taskState &&
            isRobotNeedMove == other.isRobotNeedMove &&
            zeroPositionFlag == other.zeroPositionFlag &&
            isAfterFirstStart == other.isAfterFirstStart &&
            isVoiceCtrlEnable == other.isVoiceCtrlEnable &&
            ultrasound.contentEquals(other.ultrasound) &&
            rawLength == other.rawLength
    }

    override fun hashCode(): Int {
        var result = receivedAtMs.hashCode()
        result = 31 * result + robotBasicState
        result = 31 * result + robotGaitState
        result = 31 * result + robotPolicyState
        result = 31 * result + rpy.contentHashCode()
        result = 31 * result + rpyVel.contentHashCode()
        result = 31 * result + xyzAcc.contentHashCode()
        result = 31 * result + posWorld.contentHashCode()
        result = 31 * result + velWorld.contentHashCode()
        result = 31 * result + velBody.contentHashCode()
        result = 31 * result + touchDownAndStairTrot
        result = 31 * result + isCharging
        result = 31 * result + errorState
        result = 31 * result + robotMotionState
        result = 31 * result + batteryLevel.hashCode()
        result = 31 * result + taskState
        result = 31 * result + isRobotNeedMove
        result = 31 * result + zeroPositionFlag
        result = 31 * result + isAfterFirstStart
        result = 31 * result + isVoiceCtrlEnable
        result = 31 * result + ultrasound.contentHashCode()
        result = 31 * result + rawLength
        return result
    }
}

/**
 * Tabla de estados del robot (sección 2.2 "Lookup Table for Robot Status").
 *
 * La terna `(robot_basic_state, robot_gait_state, robot_motion_state)` identifica
 * el estado exacto del firmware.
 */
enum class RobotStatus(
    val label: String,
    val basicState: Int,
    val gaitState: Int,
    val motionState: Int,
) {
    SITTING("Sitting", 1, 0, 0),
    LONG_JUMP("Long Jump", 1, 0, 11),
    PREPARE("Prepare", 4, 0, 0),
    SIT_TO_STAND("Sit-to-Stand", 5, 0, 0),
    TORQUE_STAND_FLAT_SLOW("Standing · Flat Slow", 6, 0, 0),
    STEPPING_FLAT_SLOW("Stepping · Flat Slow", 6, 0, 1),
    TWIST("Twisting", 6, 0, 2),
    TWIST_JUMP("Twist Jump", 6, 0, 4),
    TORQUE_STAND_RUG_GENERAL("Standing · RUG General", 6, 2, 0),
    STEPPING_RUG_GENERAL("Stepping · RUG General", 6, 2, 1),
    TORQUE_STAND_FLAT_MEDIUM("Standing · Flat Medium", 6, 4, 0),
    STEPPING_FLAT_MEDIUM("Stepping · Flat Medium", 6, 4, 1),
    TORQUE_STAND_FLAT_FAST("Standing · Flat Fast", 6, 5, 0),
    STEPPING_FLAT_FAST("Stepping · Flat Fast", 6, 5, 1),
    TORQUE_STAND_RUG_GRIP("Standing · RUG Grip", 6, 6, 0),
    STEPPING_RUG_GRIP("Stepping · RUG Grip", 6, 6, 1),
    MOONWALK("Moonwalk", 6, 12, 1),
    TORQUE_STAND_RUG_HSTEP("Standing · RUG H-Step", 6, 13, 0),
    STEPPING_RUG_HSTEP("Stepping · RUG H-Step", 6, 13, 1),
    SITTING_7("Sitting (7)", 7, 0, 0),
    LOSE_CONTROL("Lose Control Protection", 8, 0, 0),
    POSTURE_ADJUST("Posture Adjustment", 9, 0, 0),
    FLIPPING_OVER("Flipping Over", 11, 0, 0),
    AI_BASE("AI · Base gait", 16, 0, 1),
    AI_JUMP("AI · Jump gait", 16, 16, 1),
    AI_STAND("AI · Stand gait", 16, 18, 1),
    AI_FAST("AI · Fast gait", 16, 20, 1),
    RESET_TO_ZERO("Reset to Zero", 17, 0, 0),
    BACKFLIP("Backflip", 18, 0, 0),
    HELLO("Hello", 20, 0, 0),
    UNKNOWN("Unknown", -1, -1, -1);

    /** True si el robot está sentado/echado (basic_state 1 o 7). */
    val isSitting: Boolean
        get() = basicState == 1 && gaitState == 0 && motionState == 0 ||
            basicState == 7 && gaitState == 0 && motionState == 0

    /** True si el robot está de pie o en un estado activo controlable. */
    val isStanding: Boolean
        get() = basicState == 6 || basicState == 16

    companion object {
        /**
         * Busca el estado que corresponde a la terna. Si la terna no está en la
         * tabla devuelve [UNKNOWN].
         */
        fun resolve(basicState: Int, gaitState: Int, motionState: Int): RobotStatus =
            entries.firstOrNull {
                it != UNKNOWN &&
                    it.basicState == basicState &&
                    it.gaitState == gaitState &&
                    it.motionState == motionState
            } ?: UNKNOWN
    }
}

/**
 * Estado completo que consume la UI. Un único StateFlow en el ViewModel.
 */
data class RobotUiState(
    val connection: ConnectionState = ConnectionState(),
    val telemetry: RobotTelemetry = RobotTelemetry(),
    val velocity: VelocityCommand = VelocityCommand(),
    val orientation: BodyOrientation = BodyOrientation(),
    val gaitMode: GaitMode = GaitMode.BASIC,
    val driveMode: DriveMode = DriveMode.AXIS,
    val poseMode: Boolean = false,
    val emergencyStopped: Boolean = false,
    val lastEvent: String? = null,
) {
    /** Estado legible del robot (tabla 2.2). */
    val status: RobotStatus
        get() = telemetry.status

    /** True si el robot está de pie o en un estado activo controlable. */
    val isStanding: Boolean
        get() = status.isStanding

    /** True si el robot está sentado/echado. */
    val isSitting: Boolean
        get() = status.isSitting
}
