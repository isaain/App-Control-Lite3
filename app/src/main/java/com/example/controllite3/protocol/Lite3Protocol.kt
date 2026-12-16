package com.example.controllite3.protocol

/**
 * Constantes del protocolo UDP del DeepRobotics Lite3.
 *
 * Cabecera de 12 bytes, little-endian:
 *
 * ```
 * offset 0  uint32 code           Identificador del comando
 * offset 4  uint32 paramters_size Tamaño en bytes de `data` (0 si type = 0)
 * offset 8  uint32 type           0 = simple command, 1 = complex command
 * offset 12 ...data              Solo presente si paramters_size > 0
 * ```
 *
 * Nota: el campo se llama `paramters_size` en el protocolo original (sic).
 */
object Lite3Protocol {

    /** Bytes de cabecera fija de toda trama. */
    const val HEADER_SIZE = 12

    /** `type` para comandos simples (sin payload). */
    const val TYPE_SIMPLE = 0

    /** `type` para comandos complejos (con payload binario). */
    const val TYPE_COMPLEX = 1

    // ---------------------------------------------------------------------
    // Heartbeat
    // ---------------------------------------------------------------------

    /** Heartbeat. Se envía con `type = 0` a >= 2 Hz para mantener el enlace vivo. */
    const val CMD_HEARTBEAT = 0x21040001

    /** Intervalo de heartbeat (ms). 2 Hz => 500 ms; usamos 400 ms por margen. */
    const val HEARTBEAT_INTERVAL_MS = 400L

    /** Tiempo máximo sin telemetría antes de considerar el enlace caído. */
    const val TELEMETRY_TIMEOUT_MS = 2_000L

    // ---------------------------------------------------------------------
    // Telemetría
    // ---------------------------------------------------------------------

    /** Estado del robot (RobotStateUpload). Llega a 50 Hz con type = 1. */
    const val CODE_ROBOT_STATE_UPLOAD = 0x0901

    // ---------------------------------------------------------------------
    // Comandos de ejes (Move Mode / AI State) — type = 0, valor int16
    // ---------------------------------------------------------------------

    /** Eje X: avance/retroceso (pitch en Pose Mode). */
    const val CMD_AXIS_X = 0x21010130

    /** Eje Y: desplazamiento lateral. */
    const val CMD_AXIS_Y = 0x21010131

    /** Eje de giro: turn left/right (yaw en Pose Mode). */
    const val CMD_AXIS_TURN = 0x21010135

    /** Frecuencia mínima de envío de ejes. */
    const val AXIS_SEND_INTERVAL_MS = 50L // 20 Hz

    /** Timeout de los ejes de movimiento en Move Mode / AI State. */
    const val AXIS_TIMEOUT_MS = 250L

    /** Timeout de los ejes de orientación en Pose Mode. */
    const val POSE_TIMEOUT_MS = 1_000L

    /** Rango máximo de los ejes enteros. */
    const val AXIS_MAX = 32767

    /** Deadzones del protocolo. */
    const val DEADZONE_X = 6_553
    const val DEADZONE_Y = 12_553
    const val DEADZONE_TURN = 9_553

    // ---------------------------------------------------------------------
    // Comandos complejos de velocidad — type = 1, valor double
    // ---------------------------------------------------------------------

    /** Velocidad de avance en double, rango [-1.0, 1.0]. */
    const val CMD_COMPLEX_X = 0x0140

    /** Velocidad de giro en double, rango [-1.5, 1.5]. */
    const val CMD_COMPLEX_ANGULAR = 0x0141

    /** Velocidad lateral en double, rango [-0.5, 0.5]. */
    const val CMD_COMPLEX_Y = 0x0145

    const val RANGE_COMPLEX_X = 1.0
    const val RANGE_COMPLEX_Y = 0.5
    const val RANGE_COMPLEX_ANGULAR = 1.5

    // ---------------------------------------------------------------------
    // Acciones
    // ---------------------------------------------------------------------

    /** Stand/Sit toggle (type = 0). */
    const val CMD_STAND_SIT_TOGGLE = 0x21010202

    /** Cambio a Pose Mode (type = 0). */
    const val CMD_POSE_MODE = 0x21010D05

    /** Cambio a Move Mode (type = 0). */
    const val CMD_MOVE_MODE = 0x21010D06

    /** Parada de emergencia por software (type = 0). */
    const val CMD_EMERGENCY_STOP = 0x21020C0E

    /** Parada con guardado / salida del programa de movimiento (type = 0). */
    const val CMD_STOP_AND_SAVE = 0x21010C01

    // ---------------------------------------------------------------------
    // Gaits
    // ---------------------------------------------------------------------

    /** AI Gaits (type = 0). */
    const val GAIT_AI_BASIC = 0x2101052A
    const val GAIT_AI_FAST = 0x2101052E
    const val GAIT_AI_JUMP = 0x21010529
    const val GAIT_AI_STAND = 0x2101052C

    /** Gaits de Move Mode (type = 0), sección 1.2.5. */
    const val GAIT_FLAT_SLOW = 0x21010300
    const val GAIT_FLAT_MEDIUM = 0x21010307
    const val GAIT_FLAT_FAST = 0x21010303
    const val GAIT_FLAT_CRAWL = 0x21010406
    const val GAIT_RUG_GRIP = 0x21010402
    const val GAIT_RUG_GENERAL = 0x21010401
    const val GAIT_RUG_HSTEP = 0x21010407
}
