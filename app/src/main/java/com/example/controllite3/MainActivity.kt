package com.example.controllite3

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.controllite3.domain.GaitMode
import com.example.controllite3.input.GamepadInputHandler
import com.example.controllite3.ui.screen.RobotControlScreen
import com.example.controllite3.ui.theme.ControlLite3Theme
import com.example.controllite3.viewmodel.RobotViewModel

/**
 * Actividad única en landscape (bloqueada en el manifest).
 *
 * - Modo inmersivo: oculta barras del sistema y se mantiene la pantalla encendida.
 * - Intercepta los eventos del mando físico de la Retroid Pocket 4 / 4 Pro:
 *   [onGenericMotionEvent] para sticks y [onKeyDown]/[onKeyUp] para botones.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: RobotViewModel by viewModels()

    private lateinit var gamepad: GamepadInputHandler

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setupImmersiveMode()
        setupGamepad()

        setContent {
            ControlLite3Theme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                RobotControlScreen(
                    state = state,
                    onConnect = { ip, cmdPort, localPort, telemetryPort ->
                        viewModel.connect(ip, cmdPort, localPort, telemetryPort)
                    },
                    onDisconnect = { viewModel.disconnect() },
                    onVelocity = { f, l, a -> viewModel.setVelocity(f, l, a) },
                    onOrientation = { pan, tilt -> viewModel.setBodyOrientation(pan, tilt) },
                    onStandUp = { viewModel.standUp() },
                    onSitDown = { viewModel.sitDown() },
                    onGaitSelected = { viewModel.setGaitMode(it) },
                    onGaitNext = { viewModel.setGaitMode(nextGait(state.gaitMode).id) },
                    onGaitPrevious = { viewModel.setGaitMode(previousGait(state.gaitMode).id) },
                    onDriveMode = { viewModel.setDriveMode(it) },
                    onEmergencyStop = { viewModel.emergencyStop() },
                    onClearEmergency = { viewModel.clearEmergencyStop() },
                    onStopAndSave = { viewModel.stopAndSave() },
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) setupImmersiveMode()
    }

    // ---------------------------------------------------------------------
    // Modo inmersivo
    // ---------------------------------------------------------------------

    private fun setupImmersiveMode() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    // ---------------------------------------------------------------------
    // Gamepad
    // ---------------------------------------------------------------------

    private fun setupGamepad() {
        gamepad = GamepadInputHandler(
            object : GamepadInputHandler.Callbacks {
                override fun onMove(forward: Float, lateral: Float, angular: Float) {
                    viewModel.setVelocity(forward, lateral, angular)
                }

                override fun onOrientation(pan: Float, tilt: Float) {
                    viewModel.setBodyOrientation(pan, tilt)
                }

                override fun onStandUp() = viewModel.standUp()

                override fun onSitDown() = viewModel.sitDown()

                override fun onGaitPrevious() {
                    val current = viewModel.uiState.value.gaitMode
                    viewModel.setGaitMode(previousGait(current).id)
                }

                override fun onGaitNext() {
                    val current = viewModel.uiState.value.gaitMode
                    viewModel.setGaitMode(nextGait(current).id)
                }

                override fun onEmergencyStop() = viewModel.emergencyStop()

                override fun onTogglePoseMode() {
                    val state = viewModel.uiState.value
                    if (state.poseMode) {
                        viewModel.setGaitMode(state.gaitMode.id)
                    } else {
                        viewModel.setBodyOrientation(0.001f, 0.001f)
                    }
                }
            },
        )
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (gamepad.onGenericMotionEvent(event)) return true
        return super.onGenericMotionEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (gamepad.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (gamepad.onKeyUp(keyCode, event)) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun nextGait(current: GaitMode): GaitMode {
        val entries = GaitMode.entries
        return entries[(entries.indexOf(current) + 1) % entries.size]
    }

    private fun previousGait(current: GaitMode): GaitMode {
        val entries = GaitMode.entries
        return entries[(entries.indexOf(current) - 1 + entries.size) % entries.size]
    }
}
