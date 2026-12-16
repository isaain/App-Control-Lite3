package com.example.controllite3.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.abs

/**
 * Traduce los eventos del mando físico de la Retroid Pocket 4 / 4 Pro a acciones
 * del controlador.
 *
 * Mapeo (valores de la consola, que se reportan como un gamepad Android estándar):
 *
 *  - Left Stick  : ejes X/Y     -> velocidad lateral / frontal.
 *  - Right Stick : eje X (+ L2) -> giro; y con L2 mantenido, pan/tilt de pose.
 *  - D-Pad        : navegación de menús / gait anterior y siguiente.
 *  - A            : standUp()
 *  - B            : sitDown()
 *  - X            : ciclar gait modo siguiente
 *  - Y            : ciclar gait modo anterior
 *  - L1 / R1      : gait anterior / siguiente
 *  - L2 (hold)    : habilita el stick derecho como pan/tilt (pose)
 *  - R2           : emergencyStop()
 *  - Select       : emergencyStop()
 *  - Start        : toggle de pose / menú de configuración
 *
 * El mando se interroga mediante [onGenericMotionEvent] y [onKeyDown]. Los
 * eventos de stick llegan como [MotionEvent.ACTION_MOVE] con
 * [MotionEvent.AXIS_X]/[MotionEvent.AXIS_Y] y [MotionEvent.AXIS_RX].
 */
class GamepadInputHandler(
    private val callbacks: Callbacks,
) {

    /** Callbacks que la Activity conecta con el ViewModel. */
    interface Callbacks {
        fun onMove(forward: Float, lateral: Float, angular: Float)
        fun onOrientation(pan: Float, tilt: Float)
        fun onStandUp()
        fun onSitDown()
        fun onGaitPrevious()
        fun onGaitNext()
        fun onEmergencyStop()
        fun onTogglePoseMode()
    }

    /** True mientras L2 está presionado (habilita pose con el stick derecho). */
    var isL2Held: Boolean = false
        private set

    /** True mientras R2 está presionado. */
    private var isR2Held: Boolean = false

    /**
     * Procesa un [MotionEvent] de un gamepad.
     * @return true si el evento fue consumido.
     */
    fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_MOVE) return false
        if (!isFromGamepad(event.source)) return false

        val leftX = getCenteredAxis(event, MotionEvent.AXIS_X)
        val leftY = getCenteredAxis(event, MotionEvent.AXIS_Y)
        val rightX = getCenteredAxis(event, MotionEvent.AXIS_RX)
        val rightY = getCenteredAxis(event, MotionEvent.AXIS_RY)

        if (isL2Held) {
            // Con L2: el stick derecho controla pan (yaw) y tilt (pitch) de la pose.
            callbacks.onOrientation(pan = rightX, tilt = -rightY)
            // Movimiento cancelado mientras se orienta.
            callbacks.onMove(forward = 0f, lateral = 0f, angular = 0f)
        } else {
            // Y del stick hacia arriba es negativo en Android: lo invertimos para
            // que "adelante" sea +1.
            callbacks.onMove(
                forward = -leftY,
                lateral = leftX,
                angular = rightX,
            )
        }
        return true
    }

    /**
     * Procesa una pulsación de botón.
     * @return true si el evento fue consumido.
     */
    fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isFromGamepad(event.source)) return false

        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> {
                callbacks.onStandUp()
                true
            }

            KeyEvent.KEYCODE_BUTTON_B -> {
                callbacks.onSitDown()
                true
            }

            KeyEvent.KEYCODE_BUTTON_X -> {
                callbacks.onGaitNext()
                true
            }

            KeyEvent.KEYCODE_BUTTON_Y -> {
                callbacks.onGaitPrevious()
                true
            }

            KeyEvent.KEYCODE_BUTTON_L1 -> {
                callbacks.onGaitPrevious()
                true
            }

            KeyEvent.KEYCODE_BUTTON_R1 -> {
                callbacks.onGaitNext()
                true
            }

            KeyEvent.KEYCODE_BUTTON_L2 -> {
                isL2Held = true
                true
            }

            KeyEvent.KEYCODE_BUTTON_R2 -> {
                isR2Held = true
                callbacks.onEmergencyStop()
                true
            }

            KeyEvent.KEYCODE_BUTTON_START -> {
                callbacks.onTogglePoseMode()
                true
            }

            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                callbacks.onEmergencyStop()
                true
            }

            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            -> false // Que el D-Pad navegue la UI (focus).

            else -> false
        }
    }

    /** Procesa soltado de botones (L2 libera el modo pose). */
    fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (!isFromGamepad(event.source)) return false
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_L2 -> {
                isL2Held = false
                callbacks.onOrientation(pan = 0f, tilt = 0f)
                true
            }

            KeyEvent.KEYCODE_BUTTON_R2 -> {
                isR2Held = false
                true
            }

            else -> false
        }
    }

    private fun isFromGamepad(source: Int): Boolean =
        (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    private fun getCenteredAxis(event: MotionEvent, axis: Int): Float {
        val value = event.getAxisValue(axis)
        // Usamos la deadzone que reporta el sistema para el dispositivo.
        val deadzone = event.device?.getMotionRange(axis, event.source)?.flat ?: DEFAULT_DEADZONE
        return if (abs(value) > deadzone) value else 0f
    }

    companion object {
        private const val DEFAULT_DEADZONE = 0.12f
    }
}
